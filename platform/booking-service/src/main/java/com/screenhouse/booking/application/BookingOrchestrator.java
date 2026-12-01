package com.screenhouse.booking.application;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingOrchestrator {
    private final BookingStore store;
    private final InventoryClient inventory;
    private final byte[] callbackToken;

    public BookingOrchestrator(BookingStore store, InventoryClient inventory,
                               @Value("${booking.internal-token}") String callbackToken) {
        this.store = store; this.inventory = inventory;
        if (callbackToken == null || callbackToken.length() < 32)
            throw new IllegalStateException("BOOKING_INTERNAL_TOKEN must be at least 32 characters");
        this.callbackToken = callbackToken.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    public BookingStore.BookingView create(UUID userId, UUID showId, List<UUID> seatIds, String idempotencyKey) {
        validate(showId, seatIds, idempotencyKey);
        BookingStore.StartResult start = store.begin(userId, showId, seatIds, idempotencyKey);
        if (!"CREATING".equals(start.status())) return store.getOwned(start.bookingId(), userId);
        try {
            BookingStore.InventoryHold hold = inventory.createHold(userId, showId, seatIds, start.bookingId());
            return store.completeHold(start.bookingId(), hold);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                store.failCreation(start.bookingId());
                HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
                throw new ResponseStatusException(status == null ? HttpStatus.CONFLICT : status, "Inventory rejected the seat hold");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service is unavailable; retry with the same Idempotency-Key");
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service is unavailable");
        }
    }

    public BookingStore.BookingView paymentSucceeded(UUID bookingId, String paymentReference) {
        BookingStore.BookingView booking = store.getInternal(bookingId);
        if ("CONFIRMED".equals(booking.status())) return store.markPaid(bookingId, paymentReference);
        if (!"PENDING_PAYMENT".equals(booking.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not awaiting payment");
        try {
            inventory.confirm(booking.inventoryHoldId());
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 409) {
                store.markExpired(bookingId);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Seat hold expired; payment requires reconciliation");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory confirmation failed; retry the payment event");
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service is unavailable; retry the payment event");
        }
        return store.markPaid(bookingId, paymentReference);
    }

    public BookingStore.BookingView paymentFailed(UUID bookingId) {
        BookingStore.BookingView booking = store.getInternal(bookingId);
        if ("FAILED".equals(booking.status()) || "EXPIRED".equals(booking.status())) return booking;
        if (!"PENDING_PAYMENT".equals(booking.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not awaiting payment");
        try {
            inventory.release(booking.inventoryHoldId());
        } catch (RestClientResponseException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory release failed; retry the payment event");
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventory service is unavailable; retry the payment event");
        }
        return store.markPaymentFailed(bookingId);
    }

    public void authorizeCallback(String presented) {
        if (presented == null || !java.security.MessageDigest.isEqual(callbackToken,
                presented.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid payment service credential");
    }

    private void validate(UUID showId, List<UUID> seatIds, String key) {
        if (showId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "showId is required");
        if (key == null || key.isBlank() || key.length() > 128) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must contain 1 to 128 characters");
        if (seatIds == null || seatIds.isEmpty() || seatIds.size() > 8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select between 1 and 8 seats");
        Set<UUID> unique = new HashSet<>(seatIds);
        if (unique.size() != seatIds.size()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A seat can only appear once in a booking");
    }
}
