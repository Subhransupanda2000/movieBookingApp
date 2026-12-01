package com.screenhouse.payment.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class PaymentOrchestratorTest {
    @Test
    void invalidIdempotencyKeyStopsBeforeBookingLookup() {
        PaymentStore store = mock(PaymentStore.class);
        BookingClient bookings = mock(BookingClient.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        PaymentOrchestrator orchestrator = new PaymentOrchestrator(store, bookings, provider, new ObjectMapper(),
                "unit-test-webhook-secret-is-at-least-32-chars");

        assertThrows(ResponseStatusException.class,
                () -> orchestrator.initiate(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), " "));

        verifyNoInteractions(store, bookings, provider);
    }

    @Test
    void webhookRejectsInvalidSignatureBeforeParsingOrLookingUpPayment() {
        PaymentStore store = mock(PaymentStore.class);
        PaymentOrchestrator orchestrator = new PaymentOrchestrator(store, mock(BookingClient.class),
                mock(PaymentProvider.class), new ObjectMapper(), "unit-test-webhook-secret-is-at-least-32-chars");

        assertThrows(ResponseStatusException.class, () -> orchestrator.webhook(
                "{\"eventId\":\"evt-1\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8), "sha256=invalid"));

        verifyNoInteractions(store);
    }

    @Test
    void successfulIdempotentRetryReturnsTheExistingPaymentAfterBookingWasConfirmed() {
        PaymentStore store = mock(PaymentStore.class);
        BookingClient bookings = mock(BookingClient.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        PaymentOrchestrator orchestrator = new PaymentOrchestrator(store, bookings, provider, new ObjectMapper(),
                "unit-test-webhook-secret-is-at-least-32-chars");
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        PaymentStore.PaymentView existing = new PaymentStore.PaymentView(paymentId, bookingId, userId,
                new BigDecimal("16.50"), "USD", "SUCCEEDED", "provider-ref", "paid", Instant.now(), Instant.now());
        when(store.findByUserAndKey(userId, "pay-1")).thenReturn(Optional.of(existing));
        when(store.notified(paymentId)).thenReturn(existing);

        PaymentStore.PaymentView result = orchestrator.initiate(userId, bookingId, "pay-1");

        org.junit.jupiter.api.Assertions.assertEquals(paymentId, result.paymentId());
        verify(bookings).paymentSucceeded(bookingId, "provider-ref");
        verify(bookings, never()).get(bookingId);
        verifyNoInteractions(provider);
    }
}
