package com.screenhouse.inventory.inventory;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SeatAvailabilityCacheTest {
    @Test
    void returnsSeatMapFromRedisWithoutLoadingDatabase() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        InventoryService.SeatAvailability seat = new InventoryService.SeatAvailability(
                UUID.randomUUID(), "AVAILABLE", new BigDecimal("12.50"), "USD", null);

        UUID showId = UUID.randomUUID();
        when(values.get("inventory:seat-availability:v1:" + showId))
                .thenReturn(objectMapper().writeValueAsString(List.of(seat)));
        SeatAvailabilityCache cache = new SeatAvailabilityCache(redis, objectMapper(), new SimpleMeterRegistry(), Duration.ofSeconds(2));
        AtomicInteger databaseLoads = new AtomicInteger();

        List<InventoryService.SeatAvailability> result = cache.getOrLoad(showId, () -> {
            databaseLoads.incrementAndGet();
            return List.of();
        });

        assertEquals(List.of(seat), result);
        assertEquals(0, databaseLoads.get());
    }

    @Test
    void fallsBackToDatabaseWhenRedisIsUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenThrow(new RedisConnectionFailureException("Redis is unavailable"));
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("Redis is unavailable"));
        InventoryService.SeatAvailability seat = new InventoryService.SeatAvailability(
                UUID.randomUUID(), "AVAILABLE", new BigDecimal("12.50"), "USD", null);
        SeatAvailabilityCache cache = new SeatAvailabilityCache(redis, objectMapper(), new SimpleMeterRegistry(), Duration.ofSeconds(2));

        assertEquals(List.of(seat), cache.getOrLoad(UUID.randomUUID(), () -> List.of(seat)));
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    private static ObjectMapper objectMapper() {
        return new ObjectMapper().registerModule(new JavaTimeModule());
    }
}
