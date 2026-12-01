package com.screenhouse.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "payment")
public class Payment {
    @Id
    private UUID paymentId;
    @Column(nullable = false)
    private UUID bookingId;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(nullable = false, length = 128)
    private String idempotencyKey;
    @Column(length = 160)
    private String providerReference;
    @Column(length = 300)
    private String providerMessage;
    private Instant bookingNotifiedAt;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected Payment() { }
    public UUID getPaymentId() { return paymentId; }
    public UUID getBookingId() { return bookingId; }
    public UUID getUserId() { return userId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getProviderReference() { return providerReference; }
    public String getProviderMessage() { return providerMessage; }
    public Instant getBookingNotifiedAt() { return bookingNotifiedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void processing(String reference, String message) { status = "PROCESSING"; providerReference = reference; providerMessage = message; updatedAt = Instant.now(); }
    public void succeeded(String reference, String message) { status = "SUCCEEDED"; providerReference = reference; providerMessage = message; updatedAt = Instant.now(); }
    public void failed(String reference, String message) { status = "FAILED"; providerReference = reference; providerMessage = message; updatedAt = Instant.now(); }
    public void reconciliationRequired(String message) { status = "RECONCILIATION_REQUIRED"; providerMessage = message; updatedAt = Instant.now(); }
    public void markBookingNotified() { bookingNotifiedAt = Instant.now(); updatedAt = Instant.now(); }
}
