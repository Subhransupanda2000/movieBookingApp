package com.screenhouse.shared.eventing;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record DomainEvent(UUID eventId, String eventType, String aggregateId, Instant occurredAt,
                          Map<String, Object> data) { }
