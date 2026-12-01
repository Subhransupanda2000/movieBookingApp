package com.screenhouse.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificationConsumerTest {
    @Test
    void persistsConfirmationUsingEventIdAsDeduplicationKey() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String event = """
                {"eventId":"%s","eventType":"booking.confirmed","aggregateId":"booking-1",
                 "data":{"userId":"%s"}}
                """.formatted(eventId, userId);

        new NotificationConsumer(jdbc, new ObjectMapper()).consume(event);

        verify(jdbc).update(contains("ON CONFLICT (event_id) DO NOTHING"),
                org.mockito.ArgumentMatchers.eq(eventId), org.mockito.ArgumentMatchers.eq(userId),
                org.mockito.ArgumentMatchers.eq("booking.confirmed"), org.mockito.ArgumentMatchers.contains("confirmed"));
    }

    @Test
    void rejectsMalformedEventBeforeDatabaseWriteSoKafkaCanRetryOrDeadLetterIt() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        NotificationConsumer consumer = new NotificationConsumer(jdbc, new ObjectMapper());

        assertThrows(IllegalArgumentException.class, () -> consumer.consume("{\"eventType\":\"booking.confirmed\"}"));

        verifyNoInteractions(jdbc);
    }
}
