package com.screenhouse.inventory.inventory;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class SeatAvailabilityCache {
    private static final String KEY_PREFIX = "inventory:seat-availability:v1:";
    private static final String LOCK_PREFIX = "inventory:seat-availability:fill-lock:v1:";
    private static final Duration FILL_LOCK_TTL = Duration.ofSeconds(2);
    private static final Duration REDIS_FAILURE_COOLDOWN = Duration.ofSeconds(2);
    private static final long LOCK_WAIT_MILLIS = 100;
    private static final long LOCK_POLL_MILLIS = 20;
    private static final TypeReference<List<InventoryService.SeatAvailability>> SEAT_LIST = new TypeReference<>() { };
    private static final DefaultRedisScript<Long> RELEASE_LOCK = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration ttl;
    private final Counter hits;
    private final Counter misses;
    private final Counter failures;
    private final AtomicLong redisUnavailableUntilNanos = new AtomicLong();

    public SeatAvailabilityCache(StringRedisTemplate redis, ObjectMapper objectMapper, MeterRegistry meters,
                                 @Value("${inventory.cache.availability-ttl:PT2S}") Duration ttl) {
        if (ttl.isNegative() || ttl.isZero() || ttl.compareTo(Duration.ofMinutes(1)) > 0)
            throw new IllegalArgumentException("seat availability cache TTL must be between 0 and 1 minute");
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.ttl = ttl;
        this.hits = counter(meters, "hit");
        this.misses = counter(meters, "miss");
        this.failures = counter(meters, "error");
    }

    /**
     * Cache fill locks only coalesce duplicate reads. PostgreSQL row locks remain the booking authority.
     * If Redis is down or another loader is slow, this request falls back to PostgreSQL.
     */
    public List<InventoryService.SeatAvailability> getOrLoad(
            UUID showId, Supplier<List<InventoryService.SeatAvailability>> databaseLoader) {
        if (redisCooldownActive()) {
            misses.increment();
            return List.copyOf(databaseLoader.get());
        }
        List<InventoryService.SeatAvailability> cached = read(showId, true);
        if (cached != null) return cached;

        String lockKey = LOCK_PREFIX + showId;
        String token = UUID.randomUUID().toString();
        LockResult lock = acquireFillLock(lockKey, token);
        if (lock == LockResult.UNAVAILABLE) return loadAndCache(showId, databaseLoader);

        if (lock == LockResult.CONTENDED) {
            cached = waitForFiller(showId);
            return cached != null ? cached : loadAndCache(showId, databaseLoader);
        }

        try {
            cached = read(showId, false);
            return cached != null ? cached : loadAndCache(showId, databaseLoader);
        } finally {
            releaseFillLock(lockKey, token);
        }
    }

    public void evict(UUID showId) {
        if (redisCooldownActive()) return;
        try {
            redis.delete(KEY_PREFIX + showId);
        } catch (DataAccessException exception) {
            markRedisUnavailable();
        }
    }

    private List<InventoryService.SeatAvailability> loadAndCache(
            UUID showId, Supplier<List<InventoryService.SeatAvailability>> databaseLoader) {
        List<InventoryService.SeatAvailability> loaded = List.copyOf(databaseLoader.get());
        if (redisCooldownActive()) return loaded;
        try {
            String serialized = objectMapper.writeValueAsString(loaded);
            redis.opsForValue().set(KEY_PREFIX + showId, serialized, ttl);
        } catch (JsonProcessingException exception) {
            failures.increment();
        } catch (DataAccessException exception) {
            markRedisUnavailable();
        }
        return loaded;
    }

    private List<InventoryService.SeatAvailability> read(UUID showId, boolean countMiss) {
        if (redisCooldownActive()) {
            if (countMiss) misses.increment();
            return null;
        }
        try {
            String value = redis.opsForValue().get(KEY_PREFIX + showId);
            if (value == null) {
                if (countMiss) misses.increment();
                return null;
            }
            List<InventoryService.SeatAvailability> seats = objectMapper.readValue(value, SEAT_LIST);
            hits.increment();
            return List.copyOf(seats);
        } catch (JsonProcessingException exception) {
            failures.increment();
            try {
                redis.delete(KEY_PREFIX + showId);
            } catch (DataAccessException deleteFailure) {
                markRedisUnavailable();
            }
            return null;
        } catch (DataAccessException exception) {
            markRedisUnavailable();
            return null;
        }
    }

    private LockResult acquireFillLock(String key, String token) {
        if (redisCooldownActive()) return LockResult.UNAVAILABLE;
        try {
            Boolean acquired = redis.opsForValue().setIfAbsent(key, token, FILL_LOCK_TTL);
            return Boolean.TRUE.equals(acquired) ? LockResult.ACQUIRED : LockResult.CONTENDED;
        } catch (DataAccessException exception) {
            markRedisUnavailable();
            return LockResult.UNAVAILABLE;
        }
    }

    private List<InventoryService.SeatAvailability> waitForFiller(UUID showId) {
        long deadline = System.nanoTime() + Duration.ofMillis(LOCK_WAIT_MILLIS).toNanos();
        do {
            if (redisCooldownActive()) return null;
            try {
                Thread.sleep(LOCK_POLL_MILLIS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return null;
            }
            List<InventoryService.SeatAvailability> cached = read(showId, false);
            if (cached != null) return cached;
        } while (System.nanoTime() < deadline);
        return null;
    }

    private void releaseFillLock(String key, String token) {
        if (redisCooldownActive()) return;
        try {
            redis.execute(RELEASE_LOCK, List.of(key), token);
        } catch (DataAccessException exception) {
            markRedisUnavailable();
        }
    }

    private boolean redisCooldownActive() {
        long unavailableUntil = redisUnavailableUntilNanos.get();
        return unavailableUntil != 0 && unavailableUntil - System.nanoTime() > 0;
    }

    private void markRedisUnavailable() {
        failures.increment();
        redisUnavailableUntilNanos.set(System.nanoTime() + REDIS_FAILURE_COOLDOWN.toNanos());
    }

    private static Counter counter(MeterRegistry meters, String result) {
        return Counter.builder("inventory.seat.availability.cache.operations")
                .description("Redis cache operations for the seat availability read model")
                .tag("result", result)
                .register(meters);
    }

    private enum LockResult { ACQUIRED, CONTENDED, UNAVAILABLE }
}
