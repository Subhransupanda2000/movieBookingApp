package com.screenhouse.booking.api;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import com.screenhouse.booking.application.BookingOrchestrator;
import com.screenhouse.booking.application.BookingStore;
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

@RestController
public class BookingController {
    private final BookingOrchestrator bookings;
    private final BookingStore store;
    public BookingController(BookingOrchestrator bookings, BookingStore store) { this.bookings = bookings; this.store = store; }

    @PostMapping("/api/v1/bookings/hold")
    ResponseEntity<Envelope<BookingStore.BookingView>> create(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody CreateBooking request) {
        BookingStore.BookingView result = bookings.create(UUID.fromString(jwt.getSubject()), request.showId(), request.seatIds(), idempotencyKey);
        HttpStatus status = result.status().equals("CREATING") ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(new Envelope<>(result));
    }

    @GetMapping("/api/v1/bookings/{bookingId}")
    Envelope<BookingStore.BookingView> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return new Envelope<>(store.getOwned(bookingId, UUID.fromString(jwt.getSubject())));
    }

    @GetMapping("/internal/v1/bookings/{bookingId}")
    Envelope<BookingStore.BookingView> getInternal(@PathVariable UUID bookingId,
            @RequestHeader("X-Service-Token") String serviceToken) {
        bookings.authorizeCallback(serviceToken);
        return new Envelope<>(store.getInternal(bookingId));
    }

    @PostMapping("/internal/v1/bookings/{bookingId}/payment-succeeded")
    Envelope<BookingStore.BookingView> paymentSucceeded(@PathVariable UUID bookingId,
            @RequestHeader("X-Service-Token") String serviceToken, @Valid @RequestBody PaymentSucceeded request) {
        bookings.authorizeCallback(serviceToken);
        return new Envelope<>(bookings.paymentSucceeded(bookingId, request.paymentReference()));
    }

    @PostMapping("/internal/v1/bookings/{bookingId}/payment-failed")
    Envelope<BookingStore.BookingView> paymentFailed(@PathVariable UUID bookingId,
            @RequestHeader("X-Service-Token") String serviceToken) {
        bookings.authorizeCallback(serviceToken);
        return new Envelope<>(bookings.paymentFailed(bookingId));
    }

    public record CreateBooking(@NotNull UUID showId, @NotEmpty @Size(max = 8) List<@NotNull UUID> seatIds) { }
    public record PaymentSucceeded(@NotBlank @Size(max = 160) String paymentReference) { }
    public record Envelope<T>(T data) { }
}
