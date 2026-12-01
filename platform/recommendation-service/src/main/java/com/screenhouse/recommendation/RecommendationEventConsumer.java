package com.screenhouse.recommendation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Component
public class RecommendationEventConsumer {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public RecommendationEventConsumer(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @KafkaListener(topics = {"movie-catalogue-updated", "review-submitted", "review-published", "review-moderated"})
    @Transactional
    public void consume(String payload) throws Exception {
        JsonNode event = mapper.readTree(payload);
        String eventType = event.path("eventType").asText();
        JsonNode data = event.path("data");
        if ("movie.catalogue_changed".equals(eventType)) upsertMovie(data);
        else if ("review.submitted".equals(eventType) || "review.updated".equals(eventType) || "review.moderated".equals(eventType))
            upsertReview(data);
        else throw new IllegalArgumentException("Unsupported recommendation event: " + eventType);
    }

    private void upsertMovie(JsonNode data) {
        UUID movieId = UUID.fromString(required(data, "movieId"));
        long version = nonNegativeVersion(data);
        jdbc.update("""
                INSERT INTO recommendation_movie(movie_id,title,description,language,genre,rating,release_date,status,source_version,updated_at)
                VALUES (?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT (movie_id) DO UPDATE SET title=EXCLUDED.title,description=EXCLUDED.description,
                    language=EXCLUDED.language,genre=EXCLUDED.genre,rating=EXCLUDED.rating,release_date=EXCLUDED.release_date,
                    status=EXCLUDED.status,source_version=EXCLUDED.source_version,updated_at=EXCLUDED.updated_at
                WHERE recommendation_movie.source_version < EXCLUDED.source_version
                """, movieId, required(data, "title"), required(data, "description"), required(data, "language"),
                required(data, "genre"), decimal(data, "rating"), date(data, "releaseDate"),
                required(data, "status"), version, instant(data, "updatedAt"));
    }

    private void upsertReview(JsonNode data) {
        UUID reviewId = UUID.fromString(required(data, "reviewId"));
        long version = nonNegativeVersion(data);
        jdbc.update("""
                INSERT INTO recommendation_review(review_id,movie_id,user_id,rating,status,source_version,updated_at)
                VALUES (?,?,?,?,?,?,now())
                ON CONFLICT (review_id) DO UPDATE SET movie_id=EXCLUDED.movie_id,user_id=EXCLUDED.user_id,
                    rating=EXCLUDED.rating,status=EXCLUDED.status,source_version=EXCLUDED.source_version,updated_at=now()
                WHERE recommendation_review.source_version < EXCLUDED.source_version
                """, reviewId, UUID.fromString(required(data, "movieId")), UUID.fromString(required(data, "userId")),
                data.path("rating").asInt(), required(data, "status"), version);
    }

    private static String required(JsonNode data, String name) {
        String value = data.path(name).asText();
        if (value.isBlank()) throw new IllegalArgumentException("Event data is missing " + name);
        return value;
    }
    private static long nonNegativeVersion(JsonNode data) {
        long value = data.path("version").asLong(-1);
        if (value < 0) throw new IllegalArgumentException("Event data has an invalid version");
        return value;
    }
    private static BigDecimal decimal(JsonNode data, String name) { return data.hasNonNull(name) ? data.get(name).decimalValue() : null; }
    private static LocalDate date(JsonNode data, String name) { return data.hasNonNull(name) ? LocalDate.parse(data.get(name).asText()) : null; }
    private static Instant instant(JsonNode data, String name) { return Instant.parse(required(data, name)); }
}
