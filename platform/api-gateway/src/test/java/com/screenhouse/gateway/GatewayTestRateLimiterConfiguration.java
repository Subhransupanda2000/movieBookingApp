package com.screenhouse.gateway;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

@TestConfiguration
class GatewayTestRateLimiterConfiguration {
    @Bean
    @Primary
    TestRateLimiter testRateLimiter() {
        return new TestRateLimiter();
    }

    static class TestRateLimiter implements RateLimiter<RedisRateLimiter.Config> {
        private final AtomicBoolean allowed = new AtomicBoolean(true);
        private final Map<String, RedisRateLimiter.Config> config = new ConcurrentHashMap<>();

        @Override
        public Mono<Response> isAllowed(String routeId, String id) {
            return Mono.just(new Response(allowed.get(), Map.of()));
        }

        @Override
        public Map<String, RedisRateLimiter.Config> getConfig() {
            return config;
        }

        @Override
        public Class<RedisRateLimiter.Config> getConfigClass() {
            return RedisRateLimiter.Config.class;
        }

        @Override
        public RedisRateLimiter.Config newConfig() {
            return new RedisRateLimiter.Config();
        }

        void setAllowed(boolean value) {
            allowed.set(value);
        }
    }
}
