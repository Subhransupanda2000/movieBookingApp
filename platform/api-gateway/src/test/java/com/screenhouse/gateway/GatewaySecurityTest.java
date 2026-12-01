package com.screenhouse.gateway;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient(timeout = "5s")
@Import(GatewayTestRateLimiterConfiguration.class)
class GatewaySecurityTest {
    @Autowired
    private WebTestClient client;

    @Autowired
    private GatewayTestRateLimiterConfiguration.TestRateLimiter rateLimiter;

    @BeforeEach
    void allowRequestsUnlessTestOverridesTheLimiter() {
        rateLimiter.setAllowed(true);
    }

    @Test
    void protectedRoutesRequireBearerToken() {
        client.get().uri("/api/v1/bookings/booking-123")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void catalogueReadsArePublicAtTheGateway() {
        client.get().uri("/api/v1/movies")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void exhaustedRateLimitReturnsTooManyRequests() {
        rateLimiter.setAllowed(false);

        client.get().uri("/api/v1/movies")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void healthCheckIsPublic() {
        client.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }
}
