package com.screenhouse.booking.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class InventoryClient {
    private final RestClient client;
    private final String serviceToken;

    public InventoryClient(RestClient.Builder builder,
                           @Value("${services.inventory.url}") String inventoryUrl,
                           @Value("${services.inventory.token}") String serviceToken) {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(java.time.Duration.ofSeconds(2));
        requests.setReadTimeout(java.time.Duration.ofSeconds(5));
        this.client = builder.baseUrl(inventoryUrl).requestFactory(requests).build();
        this.serviceToken = serviceToken;
    }

    public BookingStore.InventoryHold createHold(UUID userId, UUID showId, List<UUID> seatIds, UUID bookingId) {
        Envelope<Hold> response = client.post().uri("/internal/v1/inventory/holds")
                .header("X-Service-Token", serviceToken)
                .header("Idempotency-Key", bookingId.toString())
                .body(new CreateHold(userId, showId, seatIds))
                .retrieve().body(new ParameterizedTypeReference<>() { });
        if (response == null || response.data() == null) throw new IllegalStateException("Inventory returned an empty hold response");
        Hold hold = response.data();
        return new BookingStore.InventoryHold(hold.holdId(), hold.showId(), hold.status(), hold.expiresAt(),
                hold.totalAmount(), hold.currency(), hold.seats().stream().map(seat -> new BookingStore.InventorySeat(seat.seatId(), seat.price())).toList());
    }

    public void confirm(UUID holdId) {
        client.post().uri("/internal/v1/inventory/holds/{holdId}/confirm", holdId)
                .header("X-Service-Token", serviceToken).retrieve().toBodilessEntity();
    }

    public void release(UUID holdId) {
        client.post().uri("/internal/v1/inventory/holds/{holdId}/release", holdId)
                .header("X-Service-Token", serviceToken).retrieve().toBodilessEntity();
    }

    public record CreateHold(UUID userId, UUID showId, List<UUID> seatIds) { }
    public record Envelope<T>(T data) { }
    public record Hold(UUID holdId, UUID showId, String status, Instant expiresAt,
                       BigDecimal totalAmount, String currency, List<SeatPrice> seats) { }
    public record SeatPrice(UUID seatId, BigDecimal price) { }
}
