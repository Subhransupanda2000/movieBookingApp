package com.screenhouse.inventory.inventory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class InventoryController {
    private final InventoryService inventory;
    private final byte[] serviceToken;

    public InventoryController(InventoryService inventory,
                               @Value("${inventory.internal-token}") String serviceToken) {
        this.inventory = inventory;
        if (serviceToken == null || serviceToken.length() < 32)
            throw new IllegalStateException("INVENTORY_INTERNAL_TOKEN must be at least 32 characters");
        this.serviceToken = serviceToken.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/api/v1/shows/{showId}/seats")
    List<InventoryService.SeatAvailability> availability(@PathVariable UUID showId) {
        return inventory.availability(showId);
    }

    @PostMapping("/api/v1/inventory/holds")
    ResponseEntity<Envelope<InventoryService.HoldResponse>> hold(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody HoldRequest request) {
        InventoryService.HoldResult result = inventory.createHold(UUID.fromString(jwt.getSubject()), request.showId(), request.seatIds(), idempotencyKey);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(new Envelope<>(result.hold()));
    }

    @PostMapping("/internal/v1/inventory/holds/{holdId}/confirm")
    Envelope<InventoryService.HoldResponse> confirm(@PathVariable UUID holdId,
            @RequestHeader("X-Service-Token") String token) {
        authorizeService(token);
        return new Envelope<>(inventory.confirm(holdId));
    }

    @PostMapping("/internal/v1/inventory/holds")
    ResponseEntity<Envelope<InventoryService.HoldResponse>> internalHold(
            @RequestHeader("X-Service-Token") String token,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody InternalHoldRequest request) {
        authorizeService(token);
        InventoryService.HoldResult result = inventory.createHold(request.userId(), request.showId(), request.seatIds(), idempotencyKey);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(new Envelope<>(result.hold()));
    }

    @PostMapping("/internal/v1/inventory/holds/{holdId}/release")
    Envelope<InventoryService.HoldResponse> release(@PathVariable UUID holdId,
            @RequestHeader("X-Service-Token") String token) {
        authorizeService(token);
        return new Envelope<>(inventory.release(holdId));
    }

    private void authorizeService(String presented) {
        if (presented == null || !MessageDigest.isEqual(serviceToken, presented.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid service credential");
    }

    public record HoldRequest(@NotNull UUID showId, @NotEmpty @Size(max = 8) List<@NotNull UUID> seatIds) { }
    public record InternalHoldRequest(@NotNull UUID userId, @NotNull UUID showId,
                                      @NotEmpty @Size(max = 8) List<@NotNull UUID> seatIds) { }
    public record Envelope<T>(T data) { }
}
