package com.screenhouse.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class MovieIndexConsumerTest {
    @Test
    void indexesCatalogueEventWithTimestampGuardForOutOfOrderDelivery() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID movieId = UUID.randomUUID();
        String event = """
                {"eventType":"movie.catalogue_changed","data":{"movieId":"%s","title":"Dune",
                 "description":"Sci-fi","language":"English","genre":"Sci-fi","durationMinutes":160,
                "rating":8.5,"releaseDate":"2026-01-01","status":"PUBLISHED","version":2,"updatedAt":"2026-01-01T12:00:00Z"}}
                """.formatted(movieId);

        new MovieIndexConsumer(jdbc, new ObjectMapper()).consume(event);

        verify(jdbc).update(contains("source_version < EXCLUDED.source_version"),
                org.mockito.ArgumentMatchers.eq(movieId), org.mockito.ArgumentMatchers.eq("Dune"),
                org.mockito.ArgumentMatchers.eq("Sci-fi"), org.mockito.ArgumentMatchers.eq("English"),
                org.mockito.ArgumentMatchers.eq("Sci-fi"), org.mockito.ArgumentMatchers.eq(160),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq("PUBLISHED"),
                org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsUnknownEventTypesBeforeDatabaseWrite() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        MovieIndexConsumer consumer = new MovieIndexConsumer(jdbc, new ObjectMapper());

        assertThrows(IllegalArgumentException.class, () -> consumer.consume("{\"eventType\":\"other.event\"}"));

        verifyNoInteractions(jdbc);
    }
}
