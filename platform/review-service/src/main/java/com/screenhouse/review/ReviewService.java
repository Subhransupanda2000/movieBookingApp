package com.screenhouse.review;

import com.screenhouse.shared.eventing.OutboxStore;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReviewService {
    private final JdbcTemplate jdbc;
    private final OutboxStore outbox;
    public ReviewService(JdbcTemplate jdbc, OutboxStore outbox) { this.jdbc = jdbc; this.outbox = outbox; }

    @Transactional
    public CreateResult create(UUID userId, UUID movieId, int rating, String title, String body) {
        UUID candidate = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO movie_review(review_id,movie_id,user_id,rating,title,body,status,version,created_at,updated_at)
                VALUES (?,?,?,?,?,?,'PENDING',0,now(),now())
                ON CONFLICT (movie_id,user_id) DO NOTHING
                """, candidate, movieId, userId, rating, title.trim(), body.trim());
        ReviewItem review = loadByMovieAndUser(movieId, userId);
        boolean created = review.reviewId().equals(candidate);
        if (!created) {
            if (review.rating() != rating || !review.title().equals(title.trim()) || !review.body().equals(body.trim()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "A review already exists for this movie; use PUT to update it");
            return new CreateResult(review, false);
        }
        outbox.append("review-submitted", review.reviewId().toString(), "review.submitted", review.reviewId().toString(),
                Map.of("reviewId", review.reviewId(), "movieId", movieId, "userId", userId, "rating", rating,
                        "status", "PENDING", "version", review.version()));
        return new CreateResult(review, true);
    }

    @Transactional
    public ReviewItem update(UUID userId, UUID reviewId, int rating, String title, String body, long expectedVersion) {
        ReviewItem current = loadOwnedForUpdate(reviewId, userId);
        if (current.version() != expectedVersion)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Review version is stale; reload and retry");
        if (current.status().equals("PENDING") && current.rating() == rating && current.title().equals(title.trim()) && current.body().equals(body.trim()))
            return current;
        jdbc.update("""
                UPDATE movie_review SET rating=?,title=?,body=?,status='PENDING',version=version+1,
                    moderated_at=NULL,moderated_by=NULL,moderation_note=NULL,updated_at=now()
                WHERE review_id=? AND user_id=? AND version=?
                """, rating, title.trim(), body.trim(), reviewId, userId, expectedVersion);
        ReviewItem updated = loadOwnedForUpdate(reviewId, userId);
        outbox.append("review-submitted", reviewId.toString(), "review.updated", reviewId.toString(),
                Map.of("reviewId", reviewId, "movieId", updated.movieId(), "userId", userId,
                        "rating", rating, "status", "PENDING", "version", updated.version()));
        return updated;
    }

    @Transactional
    public ReviewItem moderate(UUID moderatorId, UUID reviewId, String status, long expectedVersion, String note) {
        ReviewItem current = loadForUpdate(reviewId);
        if (current.status().equals(status)) return current;
        if (current.version() != expectedVersion)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Review version is stale; reload and retry");
        jdbc.update("""
                UPDATE movie_review SET status=?,version=version+1,moderated_at=now(),moderated_by=?,moderation_note=?,updated_at=now()
                WHERE review_id=? AND version=?
                """, status, moderatorId, note, reviewId, expectedVersion);
        ReviewItem updated = loadForUpdate(reviewId);
        Map<String, Object> data = Map.of("reviewId", reviewId, "movieId", updated.movieId(), "userId", updated.userId(),
                "rating", updated.rating(), "status", updated.status(), "version", updated.version(), "moderatorId", moderatorId);
        String topic = "PUBLISHED".equals(status) ? "review-published" : "review-moderated";
        outbox.append(topic, reviewId.toString(), "review.moderated", reviewId.toString(), data);
        return updated;
    }

    @Transactional(readOnly = true)
    public ReviewPage published(UUID movieId, int page, int size) {
        Long total = jdbc.queryForObject("SELECT count(*) FROM movie_review WHERE movie_id=? AND status='PUBLISHED'", Long.class, movieId);
        List<ReviewItem> items = jdbc.query("""
                SELECT review_id,movie_id,user_id,rating,title,body,status,version,created_at,updated_at
                FROM movie_review WHERE movie_id=? AND status='PUBLISHED'
                ORDER BY created_at DESC, review_id LIMIT ? OFFSET ?
                """, ReviewService::map, movieId, size, page * size).stream().map(ReviewItem::publicView).toList();
        long count = total == null ? 0 : total;
        return new ReviewPage(items, page, size, count, (int) Math.ceil((double) count / size));
    }

    @Transactional(readOnly = true)
    public ReviewPage pending(int page, int size) {
        Long total = jdbc.queryForObject("SELECT count(*) FROM movie_review WHERE status='PENDING'", Long.class);
        List<ReviewItem> items = jdbc.query("""
                SELECT review_id,movie_id,user_id,rating,title,body,status,version,created_at,updated_at
                FROM movie_review WHERE status='PENDING' ORDER BY created_at,review_id LIMIT ? OFFSET ?
                """, ReviewService::map, size, page * size);
        long count = total == null ? 0 : total;
        return new ReviewPage(items, page, size, count, (int) Math.ceil((double) count / size));
    }

    @Transactional(readOnly = true)
    public RatingSummary summary(UUID movieId) {
        return jdbc.queryForObject("""
                SELECT count(*) AS review_count, coalesce(avg(rating),0)::numeric(4,2) AS average_rating
                FROM movie_review WHERE movie_id=? AND status='PUBLISHED'
                """, (rs, row) -> new RatingSummary(movieId, rs.getLong("review_count"), rs.getBigDecimal("average_rating")), movieId);
    }

    private ReviewItem loadByMovieAndUser(UUID movieId, UUID userId) {
        return jdbc.query("SELECT review_id,movie_id,user_id,rating,title,body,status,version,created_at,updated_at FROM movie_review WHERE movie_id=? AND user_id=?",
                ReviewService::map, movieId, userId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Could not load review after write"));
    }
    private ReviewItem loadOwnedForUpdate(UUID reviewId, UUID userId) {
        return jdbc.query("SELECT review_id,movie_id,user_id,rating,title,body,status,version,created_at,updated_at FROM movie_review WHERE review_id=? AND user_id=? FOR UPDATE",
                ReviewService::map, reviewId, userId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found"));
    }
    private ReviewItem loadForUpdate(UUID reviewId) {
        return jdbc.query("SELECT review_id,movie_id,user_id,rating,title,body,status,version,created_at,updated_at FROM movie_review WHERE review_id=? FOR UPDATE",
                ReviewService::map, reviewId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found"));
    }
    private static ReviewItem map(ResultSet rs, int row) throws SQLException {
        return new ReviewItem(UUID.fromString(rs.getString("review_id")), UUID.fromString(rs.getString("movie_id")),
                UUID.fromString(rs.getString("user_id")), rs.getInt("rating"), rs.getString("title"), rs.getString("body"),
                rs.getString("status"), rs.getLong("version"), rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
    }

    public record ReviewItem(UUID reviewId, UUID movieId, UUID userId, int rating, String title, String body,
                             String status, long version, Instant createdAt, Instant updatedAt) {
        ReviewItem publicView() { return new ReviewItem(reviewId, movieId, null, rating, title, body, status, version, createdAt, updatedAt); }
    }
    public record CreateResult(ReviewItem review, boolean created) { }
    public record ReviewPage(List<ReviewItem> items, int page, int size, long totalElements, int totalPages) { }
    public record RatingSummary(UUID movieId, long reviewCount, BigDecimal averageRating) { }
}
