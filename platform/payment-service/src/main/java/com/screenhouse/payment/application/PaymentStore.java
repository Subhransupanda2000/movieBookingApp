package com.screenhouse.payment.application;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.screenhouse.payment.domain.Payment;
import com.screenhouse.payment.domain.PaymentRepository;
import com.screenhouse.shared.eventing.OutboxStore;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentStore {
    private final PaymentRepository payments;
    private final JdbcTemplate jdbc;
    private final OutboxStore outbox;
    public PaymentStore(PaymentRepository payments, JdbcTemplate jdbc, OutboxStore outbox) { this.payments = payments; this.jdbc = jdbc; this.outbox = outbox; }

    @Transactional
    public BeginResult begin(UUID userId, UUID bookingId, BigDecimal amount, String currency, String key) {
        UUID candidate = UUID.randomUUID();
        Instant now = databaseNow();
        jdbc.update("""
                INSERT INTO payment (payment_id,booking_id,user_id,amount,currency,status,idempotency_key,created_at,updated_at)
                VALUES (?, ?, ?, ?, ?, 'PROCESSING', ?, ?, ?)
                ON CONFLICT (user_id,idempotency_key) DO NOTHING
                """, candidate, bookingId, userId, amount, currency, key, Timestamp.from(now), Timestamp.from(now));
        Payment payment = payments.findForUpdateByUserAndKey(userId, key)
                .orElseThrow(() -> new IllegalStateException("Could not persist payment idempotency record"));
        if (!payment.getBookingId().equals(bookingId) || payment.getAmount().compareTo(amount) != 0 || !payment.getCurrency().equals(currency))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another payment request");
        boolean created = payment.getPaymentId().equals(candidate);
        if (created) outbox.append("payment-initiated", payment.getPaymentId().toString(), "payment.initiated", payment.getPaymentId().toString(),
                Map.of("paymentId", payment.getPaymentId(), "bookingId", bookingId, "userId", userId, "amount", amount, "currency", currency));
        return new BeginResult(view(payment), created);
    }

    @Transactional
    public PaymentView processing(UUID paymentId, String reference, String message) {
        Payment payment = locked(paymentId);
        if (!terminal(payment.getStatus())) payment.processing(reference, message);
        return view(payment);
    }

    @Transactional
    public PaymentView succeeded(UUID paymentId, String reference, String message) {
        Payment payment = locked(paymentId);
        boolean changed = !"SUCCEEDED".equals(payment.getStatus()) && !"RECONCILIATION_REQUIRED".equals(payment.getStatus());
        if ("FAILED".equals(payment.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment has already failed");
        if (!"RECONCILIATION_REQUIRED".equals(payment.getStatus())) payment.succeeded(reference, message);
        if (changed) outbox.append("payment-successful", payment.getPaymentId().toString(), "payment.succeeded", payment.getPaymentId().toString(),
                Map.of("paymentId", payment.getPaymentId(), "bookingId", payment.getBookingId(), "userId", payment.getUserId(),
                        "amount", payment.getAmount(), "currency", payment.getCurrency(), "providerReference", reference == null ? "" : reference));
        return view(payment);
    }

    @Transactional
    public PaymentView failed(UUID paymentId, String reference, String message) {
        Payment payment = locked(paymentId);
        boolean changed = !"FAILED".equals(payment.getStatus());
        if ("SUCCEEDED".equals(payment.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment has already succeeded");
        if (!"RECONCILIATION_REQUIRED".equals(payment.getStatus())) payment.failed(reference, message);
        if (changed && "FAILED".equals(payment.getStatus())) outbox.append("payment-failed", payment.getPaymentId().toString(), "payment.failed", payment.getPaymentId().toString(),
                Map.of("paymentId", payment.getPaymentId(), "bookingId", payment.getBookingId(), "userId", payment.getUserId(),
                        "amount", payment.getAmount(), "currency", payment.getCurrency(), "providerReference", reference == null ? "" : reference));
        return view(payment);
    }

    @Transactional
    public PaymentView reconciliationRequired(UUID paymentId, String message) {
        Payment payment = locked(paymentId);
        payment.reconciliationRequired(message);
        payment.markBookingNotified();
        return view(payment);
    }

    @Transactional
    public PaymentView notified(UUID paymentId) {
        Payment payment = locked(paymentId);
        payment.markBookingNotified();
        return view(payment);
    }

    @Transactional
    public List<PaymentView> unnotified() {
        return payments.lockUnnotified(PageRequest.of(0, 100)).stream().map(this::view).toList();
    }

    @Transactional
    public PaymentView getByReferenceForUpdate(String reference) {
        return view(payments.findForUpdateByProviderReference(reference)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found")));
    }

    @Transactional(readOnly = true)
    public PaymentView getOwned(UUID paymentId, UUID userId) {
        return view(payments.findByPaymentIdAndUserId(paymentId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found")));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<PaymentView> findByUserAndKey(UUID userId, String key) {
        return payments.findByUserIdAndIdempotencyKey(userId, key).map(this::view);
    }

    private Payment locked(UUID paymentId) {
        return payments.findForUpdateById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    private PaymentView view(Payment payment) {
        return new PaymentView(payment.getPaymentId(), payment.getBookingId(), payment.getUserId(), payment.getAmount(),
                payment.getCurrency(), payment.getStatus(), payment.getProviderReference(), payment.getProviderMessage(),
                payment.getCreatedAt(), payment.getUpdatedAt());
    }
    private static boolean terminal(String status) { return List.of("SUCCEEDED", "FAILED", "RECONCILIATION_REQUIRED").contains(status); }
    private Instant databaseNow() { return jdbc.queryForObject("select now()", (rs, row) -> rs.getTimestamp(1).toInstant()); }
    public record BeginResult(PaymentView payment, boolean created) { }
    public record PaymentView(UUID paymentId, UUID bookingId, UUID userId, BigDecimal amount, String currency,
                              String status, String providerReference, String providerMessage,
                              Instant createdAt, Instant updatedAt) { }
}
