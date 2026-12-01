package com.screenhouse.shared.eventing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OutboxStoreTest {
    @Test
    void serializesDomainEventAndWritesItToCallersDatabaseTransaction() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        OutboxStore store = new OutboxStore(jdbc, new ObjectMapper().registerModule(new JavaTimeModule()));
        UUID bookingId = UUID.randomUUID();
        UUID eventId = store.append("booking-confirmed", bookingId.toString(), "booking.confirmed", bookingId.toString(),
                Map.of("bookingId", bookingId, "status", "CONFIRMED"));

        var payloadCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(contains("INSERT INTO outbox_event"), eq(eventId), eq("booking-confirmed"),
                eq(bookingId.toString()), payloadCaptor.capture());
        DomainEvent event = new ObjectMapper().registerModule(new JavaTimeModule()).readValue(payloadCaptor.getValue(), DomainEvent.class);
        assertEquals(eventId, event.eventId());
        assertEquals("booking.confirmed", event.eventType());
        assertEquals(bookingId.toString(), event.aggregateId());
        assertNotNull(event.occurredAt());
        assertEquals("CONFIRMED", event.data().get("status"));
    }
}
