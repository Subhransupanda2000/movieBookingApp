package com.screenhouse.user.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class UserProfileConsumer {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public UserProfileConsumer(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @KafkaListener(topics = "user-registered")
    @Transactional
    public void consume(String payload) throws Exception {
        JsonNode event = mapper.readTree(payload);
        if (!"user.registered".equals(event.path("eventType").asText()))
            throw new IllegalArgumentException("Unsupported user event type");
        JsonNode data = event.path("data");
        UUID userId = UUID.fromString(required(data, "userId"));
        String name = required(data, "name");
        String phone = data.hasNonNull("phone") ? data.get("phone").asText() : null;
        jdbc.update("""
                INSERT INTO user_profile(user_id,name,phone,version,created_at,updated_at)
                VALUES (?,?,?,0,now(),now()) ON CONFLICT (user_id) DO NOTHING
                """, userId, name, phone);
    }

    private static String required(JsonNode data, String field) {
        String value = data.path(field).asText();
        if (value.isBlank()) throw new IllegalArgumentException("User event is missing " + field);
        return value;
    }
}
