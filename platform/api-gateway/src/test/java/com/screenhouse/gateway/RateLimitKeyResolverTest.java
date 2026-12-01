package com.screenhouse.gateway;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RateLimitKeyResolverTest {
    @Test
    void usesAuthenticatedPrincipalAsHashedUserKey() {
        assertEquals("user:" + digest("customer-42"), RateLimitKeyResolver.userKey("customer-42"));
    }

    @Test
    void usesSocketPeerForAnonymousRequestsByDefault() {
        var request = MockServerHttpRequest.get("/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("192.0.2.14", 8080)).build();
        var exchange = MockServerWebExchange.from(request);

        String key = new RateLimitKeyResolver(0).resolve(exchange).block(Duration.ofSeconds(3));

        assertEquals(RateLimitKeyResolver.clientKey("192.0.2.14"), key);
    }

    @Test
    void resolvesClientIpThroughConfiguredTrustedProxyCount() {
        var request = MockServerHttpRequest.get("/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("10.0.0.8", 8080))
                .header("X-Forwarded-For", "198.51.100.20").build();
        var exchange = MockServerWebExchange.from(request);

        String key = new RateLimitKeyResolver(1).resolve(exchange).block(Duration.ofSeconds(3));

        assertEquals(RateLimitKeyResolver.clientKey("198.51.100.20"), key);
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
