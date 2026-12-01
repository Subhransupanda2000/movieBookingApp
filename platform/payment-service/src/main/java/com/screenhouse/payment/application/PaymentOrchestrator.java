package com.screenhouse.payment.application;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.screenhouse.payment.application.PaymentProvider.Outcome;
import com.screenhouse.payment.application.PaymentProvider.ProviderResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentOrchestrator {
    private final PaymentStore payments;
    private final BookingClient bookings;
    private final PaymentProvider provider;
    private final ObjectMapper objectMapper;
    private final byte[] webhookSecret;

    public PaymentOrchestrator(PaymentStore payments, BookingClient bookings, PaymentProvider provider,
                               ObjectMapper objectMapper, @Value("${payment.webhook-secret}") String webhookSecret) {
        this.payments = payments; this.bookings = bookings; this.provider = provider; this.objectMapper = objectMapper;
        if (webhookSecret == null || webhookSecret.length() < 32)
            throw new IllegalStateException("PAYMENT_WEBHOOK_SECRET must be at least 32 characters");
        this.webhookSecret = webhookSecret.getBytes(StandardCharsets.UTF_8);
    }

    public PaymentStore.PaymentView initiate(UUID userId, UUID bookingId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must contain 1 to 128 characters");
        PaymentStore.PaymentView existing = payments.findByUserAndKey(userId, idempotencyKey).orElse(null);
        if (existing != null) {
            if (!existing.bookingId().equals(bookingId))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another payment request");
            return processPayment(existing);
        }

        BookingClient.BookingSnapshot booking;
        try { booking = bookings.get(bookingId); }
        catch (RestClientResponseException exception) {
            HttpStatus status = exception.getStatusCode().value() == 404 ? HttpStatus.NOT_FOUND : HttpStatus.SERVICE_UNAVAILABLE;
            throw new ResponseStatusException(status, "Booking service could not validate this booking");
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking service is unavailable");
        }
        if (!booking.userId().equals(userId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found");
        if (!"PENDING_PAYMENT".equals(booking.status()) || booking.expiresAt() == null || !booking.expiresAt().isAfter(java.time.Instant.now()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not accepting payment");
        if (booking.totalAmount() == null || booking.totalAmount().compareTo(BigDecimal.ZERO) <= 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking has no payable amount");

        PaymentStore.BeginResult begin = payments.begin(userId, bookingId, booking.totalAmount(), booking.currency(), idempotencyKey);
        return processPayment(begin.payment());
    }

    private PaymentStore.PaymentView processPayment(PaymentStore.PaymentView payment) {
        if ("SUCCEEDED".equals(payment.status())) return notifyBooking(payment);
        if ("FAILED".equals(payment.status()) || "RECONCILIATION_REQUIRED".equals(payment.status())) return payment;

        ProviderResult result = provider.charge(payment.paymentId(), payment.amount(), payment.currency());
        payment = switch (result.outcome()) {
            case PROCESSING -> payments.processing(payment.paymentId(), result.reference(), result.message());
            case SUCCEEDED -> payments.succeeded(payment.paymentId(), result.reference(), result.message());
            case FAILED -> payments.failed(payment.paymentId(), result.reference(), result.message());
        };
        return switch (result.outcome()) {
            case PROCESSING -> payment;
            case SUCCEEDED, FAILED -> notifyBooking(payment);
        };
    }

    public PaymentStore.PaymentView webhook(byte[] body, String signature) {
        verifySignature(body, signature);
        WebhookEvent event;
        try { event = objectMapper.readValue(body, WebhookEvent.class); }
        catch (Exception exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook body is invalid JSON"); }
        if (event.eventId() == null || event.eventId().isBlank() || event.providerReference() == null || event.providerReference().isBlank() || event.outcome() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook eventId, providerReference, and outcome are required");
        PaymentStore.PaymentView payment = payments.getByReferenceForUpdate(event.providerReference());
        Outcome outcome;
        try { outcome = Outcome.valueOf(event.outcome().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported payment outcome"); }
        if (outcome == Outcome.PROCESSING) return payments.processing(payment.paymentId(), event.providerReference(), event.message());
        payment = outcome == Outcome.SUCCEEDED
                ? payments.succeeded(payment.paymentId(), event.providerReference(), event.message())
                : payments.failed(payment.paymentId(), event.providerReference(), event.message());
        return notifyBooking(payment);
    }

    public PaymentStore.PaymentView retryNotification(PaymentStore.PaymentView payment) { return notifyBooking(payment); }

    private PaymentStore.PaymentView notifyBooking(PaymentStore.PaymentView payment) {
        try {
            if ("SUCCEEDED".equals(payment.status())) bookings.paymentSucceeded(payment.bookingId(), payment.providerReference());
            else if ("FAILED".equals(payment.status())) bookings.paymentFailed(payment.bookingId());
            else return payment;
            return payments.notified(payment.paymentId());
        } catch (RestClientResponseException exception) {
            if ("SUCCEEDED".equals(payment.status()) && exception.getStatusCode().value() == 409)
                return payments.reconciliationRequired(payment.paymentId(), "Provider charged, but booking could not confirm the expired seat hold");
            if ("FAILED".equals(payment.status()) && exception.getStatusCode().value() == 409)
                return payments.notified(payment.paymentId());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking update failed; payment notification will be retried");
        } catch (ResourceAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking service is unavailable; payment notification will be retried");
        }
    }

    private void verifySignature(byte[] body, String presented) {
        if (presented == null || presented.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Payment signature is required");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret, "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(body));
            String normalized = presented.startsWith("sha256=") ? presented.substring(7) : presented;
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), normalized.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII)))
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Payment signature is invalid");
        } catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw new IllegalStateException("HMAC-SHA256 is unavailable", exception); }
    }

    public record WebhookEvent(String eventId, String providerReference, String outcome, String message) { }
}
