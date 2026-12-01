package com.screenhouse.shared.eventing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public class OutboxStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public OutboxStore(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    /** Joins the caller's transaction so business state and its event are committed atomically. */
    public UUID append(String topic, String key, String type, String aggregateId, Map<String, Object> data) {
        UUID eventId = UUID.randomUUID();
        try {
            String payload = mapper.writeValueAsString(new DomainEvent(eventId, type, aggregateId, Instant.now(), data));
            jdbc.update("INSERT INTO outbox_event(event_id,topic,event_key,payload,status,attempts,next_attempt_at,created_at) VALUES (?,?,?,?,'PENDING',0,now(),now())",
                    eventId, topic, key, payload);
            return eventId;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Could not serialize outbox event " + type, e);
        }
    }
}
