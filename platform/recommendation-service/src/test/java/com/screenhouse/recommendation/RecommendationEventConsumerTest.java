package com.screenhouse.recommendation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationEventConsumerTest {
    @Mock JdbcTemplate jdbc;
    private RecommendationEventConsumer consumer;

    @BeforeEach
    void setUp() { consumer = new RecommendationEventConsumer(jdbc, new ObjectMapper()); }

    @Test
    void appliesMovieEventsOnlyWhenSourceVersionIsNewer() throws Exception {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        consumer.consume("""
                {"eventType":"movie.catalogue_changed","data":{"movieId":"10000000-0000-0000-0000-000000000001",
                "title":"Example","description":"A film","language":"English","genre":"Drama","rating":8.2,
                "releaseDate":"2026-12-01","status":"PUBLISHED","version":7,"updatedAt":"2026-12-01T10:00:00Z"}}
                """);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("WHERE recommendation_movie.source_version < EXCLUDED.source_version"));
    }

    @Test
    void appliesReviewModerationEventsWithVersionGuard() throws Exception {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        consumer.consume("""
                {"eventType":"review.moderated","data":{"reviewId":"20000000-0000-0000-0000-000000000001",
                "movieId":"10000000-0000-0000-0000-000000000001","userId":"30000000-0000-0000-0000-000000000001",
                "rating":5,"status":"PUBLISHED","version":2}}
                """);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("WHERE recommendation_review.source_version < EXCLUDED.source_version"));
    }
}
