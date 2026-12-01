package com.screenhouse.payment.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class BookingClient {
    private final RestClient client;
    private final String serviceToken;

    public BookingClient(RestClient.Builder builder, @Value("${services.booking.url}") String bookingUrl,
                         @Value("${services.booking.token}") String serviceToken) {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(java.time.Duration.ofSeconds(2));
        requests.setReadTimeout(java.time.Duration.ofSeconds(5));
        this.client = builder.baseUrl(bookingUrl).requestFactory(requests).build();
        this.serviceToken = serviceToken;
    }

    public BookingSnapshot get(UUID bookingId) {
        Envelope<BookingSnapshot> response = client.get().uri("/internal/v1/bookings/{bookingId}", bookingId)
                .header("X-Service-Token", serviceToken).retrieve()
                .body(new ParameterizedTypeReference<>() { });
        if (response == null || response.data() == null) throw new IllegalStateException("Booking service returned an empty response");
        return response.data();
    }

    public void paymentSucceeded(UUID bookingId, String reference) {
        client.post().uri("/internal/v1/bookings/{bookingId}/payment-succeeded", bookingId)
                .header("X-Service-Token", serviceToken).body(new PaymentSucceeded(reference))
                .retrieve().toBodilessEntity();
    }

    public void paymentFailed(UUID bookingId) {
        client.post().uri("/internal/v1/bookings/{bookingId}/payment-failed", bookingId)
                .header("X-Service-Token", serviceToken).retrieve().toBodilessEntity();
    }

    public record Envelope<T>(T data) { }
    public record BookingSnapshot(UUID bookingId, UUID userId, UUID showId, String status, UUID inventoryHoldId,
                                  BigDecimal totalAmount, String currency, Instant expiresAt, String paymentReference) { }
    public record PaymentSucceeded(String paymentReference) { }
}
