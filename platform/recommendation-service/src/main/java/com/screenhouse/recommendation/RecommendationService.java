package com.screenhouse.recommendation;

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
public class RecommendationService {
    private static final String SELECT_COLUMNS = "m.movie_id,m.title,m.genre,m.language,m.rating";
    private final JdbcTemplate jdbc;
    private final OutboxStore outbox;

    public RecommendationService(JdbcTemplate jdbc, OutboxStore outbox) { this.jdbc = jdbc; this.outbox = outbox; }

    @Transactional(readOnly = true)
    public RecommendationPage trending(int limit) {
        validateLimit(limit);
        List<RecommendationItem> items = jdbc.query("""
                SELECT %s, (coalesce(m.rating,0) * 0.20 + ln(1 + coalesce(stats.review_count,0)) * 0.55
                    + coalesce(stats.average_rating,0) * 0.25)::numeric(10,4) AS score,
                    'Popular with viewers' AS reason
                FROM recommendation_movie m
                LEFT JOIN (SELECT movie_id,count(*) AS review_count,avg(rating)::numeric AS average_rating
                           FROM recommendation_review WHERE status='PUBLISHED' GROUP BY movie_id) stats ON stats.movie_id=m.movie_id
                WHERE m.status='PUBLISHED'
                ORDER BY score DESC, m.release_date DESC NULLS LAST, m.movie_id
                LIMIT ?
                """.formatted(SELECT_COLUMNS), RecommendationService::mapRecommendation, limit);
        return new RecommendationPage(items, "TRENDING", Instant.now());
    }

    @Transactional(readOnly = true)
    public RecommendationPage personalized(UUID userId, int limit) {
        validateLimit(limit);
        List<RecommendationItem> items = jdbc.query("""
                WITH genre_affinity AS (
                    SELECT lower(m.genre) AS genre, sum(s.weight)::numeric AS affinity
                    FROM user_movie_signal s JOIN recommendation_movie m ON m.movie_id=s.movie_id
                    WHERE s.user_id=? AND s.active AND s.signal_type IN ('VIEW','FAVORITE')
                    GROUP BY lower(m.genre)
                    UNION ALL
                    SELECT lower(m.genre) AS genre, sum((r.rating - 3) * 1.5)::numeric AS affinity
                    FROM recommendation_review r JOIN recommendation_movie m ON m.movie_id=r.movie_id
                    WHERE r.user_id=? AND r.status='PUBLISHED'
                    GROUP BY lower(m.genre)
                ), affinity AS (
                    SELECT genre,sum(affinity) AS value FROM genre_affinity GROUP BY genre
                ), review_stats AS (
                    SELECT movie_id,count(*) AS review_count,avg(rating)::numeric AS average_rating
                    FROM recommendation_review WHERE status='PUBLISHED' GROUP BY movie_id
                )
                SELECT %s,
                    (coalesce(a.value,0) + coalesce(m.rating,0) * 0.20
                     + ln(1 + coalesce(rs.review_count,0)) * 0.35
                     + coalesce(rs.average_rating,0) * 0.15)::numeric(10,4) AS score,
                    CASE WHEN coalesce(a.value,0) > 0 THEN 'Similar to genres you enjoyed'
                         ELSE 'Popular with viewers' END AS reason
                FROM recommendation_movie m
                LEFT JOIN affinity a ON a.genre=lower(m.genre)
                LEFT JOIN review_stats rs ON rs.movie_id=m.movie_id
                WHERE m.status='PUBLISHED'
                  AND NOT EXISTS (SELECT 1 FROM user_movie_signal s WHERE s.user_id=? AND s.movie_id=m.movie_id AND s.active)
                ORDER BY score DESC, m.release_date DESC NULLS LAST, m.movie_id
                LIMIT ?
                """.formatted(SELECT_COLUMNS), RecommendationService::mapRecommendation, userId, userId, userId, limit);
        return new RecommendationPage(items, "PERSONALIZED", Instant.now());
    }

    @Transactional
    public InteractionResult record(UUID userId, String idempotencyKey, UUID movieId, SignalType signalType) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must contain 1 to 128 characters");
        if (signalType == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "signalType is required");
        Interaction previous = jdbc.query("""
                SELECT interaction_id,movie_id,signal_type FROM recommendation_interaction WHERE user_id=? AND idempotency_key=?
                """, rs -> rs.next() ? new Interaction(UUID.fromString(rs.getString("interaction_id")),
                UUID.fromString(rs.getString("movie_id")), SignalType.valueOf(rs.getString("signal_type"))) : null,
                userId, idempotencyKey);
        if (previous != null) {
            if (!previous.movieId().equals(movieId) || previous.signalType() != signalType)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used with another interaction");
            return new InteractionResult(previous.interactionId(), movieId, signalType, false);
        }
        Boolean available = jdbc.query("SELECT EXISTS(SELECT 1 FROM recommendation_movie WHERE movie_id=? AND status='PUBLISHED')",
                rs -> rs.next() && rs.getBoolean(1), movieId);
        if (!Boolean.TRUE.equals(available)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Published movie not found in recommendation catalogue");

        UUID candidateId = UUID.randomUUID();
        int inserted = jdbc.update("""
                INSERT INTO recommendation_interaction(interaction_id,user_id,idempotency_key,movie_id,signal_type)
                VALUES (?,?,?,?,?) ON CONFLICT (user_id,idempotency_key) DO NOTHING
                """, candidateId, userId, idempotencyKey, movieId, signalType.name());
        Interaction interaction = jdbc.query("""
                SELECT interaction_id,movie_id,signal_type FROM recommendation_interaction WHERE user_id=? AND idempotency_key=?
                """, rs -> rs.next() ? new Interaction(UUID.fromString(rs.getString("interaction_id")),
                UUID.fromString(rs.getString("movie_id")), SignalType.valueOf(rs.getString("signal_type"))) : null,
                userId, idempotencyKey);
        if (interaction == null) throw new IllegalStateException("Could not load interaction after write");
        if (!interaction.movieId().equals(movieId) || interaction.signalType() != signalType)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used with another interaction");
        boolean created = inserted == 1;
        if (created) {
            jdbc.update("""
                    INSERT INTO user_movie_signal(user_id,movie_id,signal_type,weight,active,updated_at)
                    VALUES (?,?,?,?,true,now())
                    ON CONFLICT (user_id,movie_id,signal_type) DO UPDATE SET
                        weight=CASE WHEN EXCLUDED.signal_type='VIEW' THEN LEAST(5,user_movie_signal.weight + EXCLUDED.weight)
                                    ELSE EXCLUDED.weight END,
                        active=true,updated_at=now()
                    """, userId, movieId, signalType.name(), signalType.weight());
            outbox.append("recommendation-signal-recorded", interaction.interactionId().toString(),
                    "recommendation.signal_recorded", interaction.interactionId().toString(),
                    Map.of("interactionId", interaction.interactionId(), "userId", userId, "movieId", movieId,
                            "signalType", signalType.name(), "occurredAt", Instant.now()));
        }
        return new InteractionResult(interaction.interactionId(), movieId, signalType, created);
    }

    private static void validateLimit(int limit) {
        if (limit < 1 || limit > 50) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and 50");
    }

    private static RecommendationItem mapRecommendation(ResultSet rs, int row) throws SQLException {
        return new RecommendationItem(UUID.fromString(rs.getString("movie_id")), rs.getString("title"), rs.getString("genre"),
                rs.getString("language"), rs.getBigDecimal("rating"), rs.getBigDecimal("score"), rs.getString("reason"));
    }

    private record Interaction(UUID interactionId, UUID movieId, SignalType signalType) { }
    public enum SignalType {
        VIEW(new BigDecimal("0.25")), FAVORITE(new BigDecimal("3.00")), DISMISS(new BigDecimal("-5.00"));
        private final BigDecimal weight;
        SignalType(BigDecimal weight) { this.weight = weight; }
        BigDecimal weight() { return weight; }
    }
    public record RecommendationItem(UUID movieId, String title, String genre, String language, BigDecimal rating,
                                     BigDecimal score, String reason) { }
    public record RecommendationPage(List<RecommendationItem> items, String type, Instant generatedAt) { }
    public record InteractionResult(UUID interactionId, UUID movieId, SignalType signalType, boolean created) { }
}
