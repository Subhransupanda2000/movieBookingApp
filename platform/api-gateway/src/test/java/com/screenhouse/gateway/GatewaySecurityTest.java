package com.screenhouse.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewaySecurityTest {
    @Autowired
    private WebTestClient client;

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
    void healthCheckIsPublic() {
        client.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }
}
