package com.screenhouse.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class NotificationConsumer {
    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public NotificationConsumer(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @KafkaListener(topics = {"booking-confirmed", "booking-cancelled", "payment-failed", "notification-requested"})
    @Transactional
    public void consume(String payload) throws Exception {
        JsonNode event = mapper.readTree(payload);
        UUID eventId = UUID.fromString(event.path("eventId").asText());
        String eventType = required(event, "eventType");
        String aggregateId = required(event, "aggregateId");
        JsonNode data = event.path("data");
        String userValue = data.path("userId").asText(null);
        UUID userId = userValue == null || userValue.isBlank() ? null : UUID.fromString(userValue);
        String message = messageFor(eventType, data, aggregateId);
        int inserted = jdbc.update("""
                INSERT INTO notification_delivery(event_id,user_id,event_type,channel,status,content,created_at)
                VALUES (?,?,?,'LOG_ONLY','ACCEPTED',?,now()) ON CONFLICT (event_id) DO NOTHING
                """, eventId, userId, eventType, message);
        if (inserted == 1) log.info("Notification accepted: type={} aggregate={} user={} message={}", eventType, aggregateId, userId, message);
        else log.debug("Duplicate notification event ignored: {}", eventId);
    }

    private static String messageFor(String eventType, JsonNode data, String aggregateId) {
        return switch (eventType) {
            case "booking.confirmed" -> "Booking " + aggregateId + " is confirmed";
            case "booking.payment_failed", "payment.failed" -> "Payment for booking " + data.path("bookingId").asText(aggregateId) + " failed";
            case "booking.expired" -> "Booking " + aggregateId + " expired before payment completed";
            case "notification.requested" -> data.path("message").asText("A booking update is available");
            default -> "Booking " + aggregateId + " status changed";
        };
    }

    private static String required(JsonNode node, String field) {
        String value = node.path(field).asText();
        if (value.isBlank()) throw new IllegalArgumentException("Event is missing " + field);
        return value;
    }
}
