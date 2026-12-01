package com.screenhouse.search;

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
public class MovieIndexConsumer {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public MovieIndexConsumer(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @KafkaListener(topics = "movie-catalogue-updated")
    @Transactional
    public void consume(String payload) throws Exception {
        JsonNode event = mapper.readTree(payload);
        if (!"movie.catalogue_changed".equals(event.path("eventType").asText()))
            throw new IllegalArgumentException("Unsupported movie catalogue event type");
        JsonNode data = event.path("data");
        UUID movieId = UUID.fromString(required(data, "movieId"));
        long version = data.path("version").asLong(-1);
        if (version < 0) throw new IllegalArgumentException("Movie event is missing version");
        Instant updatedAt = Instant.parse(required(data, "updatedAt"));
        jdbc.update("""
                INSERT INTO search_movie(movie_id,title,description,language,genre,duration_minutes,rating,release_date,poster_url,status,source_version,source_updated_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT (movie_id) DO UPDATE SET
                    title=EXCLUDED.title, description=EXCLUDED.description, language=EXCLUDED.language,
                    genre=EXCLUDED.genre, duration_minutes=EXCLUDED.duration_minutes, rating=EXCLUDED.rating,
                    release_date=EXCLUDED.release_date, poster_url=EXCLUDED.poster_url, status=EXCLUDED.status,
                    source_version=EXCLUDED.source_version, source_updated_at=EXCLUDED.source_updated_at
                WHERE search_movie.source_version < EXCLUDED.source_version
                """, movieId, required(data, "title"), required(data, "description"), required(data, "language"),
                required(data, "genre"), data.path("durationMinutes").asInt(), decimal(data, "rating"),
                date(data, "releaseDate"), nullableText(data, "posterUrl"), required(data, "status"), version, updatedAt);
    }

    private static String required(JsonNode data, String name) {
        String value = data.path(name).asText();
        if (value.isBlank()) throw new IllegalArgumentException("Movie event is missing " + name);
        return value;
    }
    private static BigDecimal decimal(JsonNode data, String field) { return data.hasNonNull(field) ? data.get(field).decimalValue() : null; }
    private static LocalDate date(JsonNode data, String field) { return data.hasNonNull(field) ? LocalDate.parse(data.get(field).asText()) : null; }
    private static String nullableText(JsonNode data, String field) { return data.hasNonNull(field) ? data.get(field).asText() : null; }
}
