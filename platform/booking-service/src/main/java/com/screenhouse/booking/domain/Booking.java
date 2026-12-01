package com.screenhouse.booking.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "booking")
public class Booking {
    @Id
    private UUID bookingId;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false)
    private UUID showId;
    private UUID inventoryHoldId;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(precision = 10, scale = 2)
    private BigDecimal totalAmount;
    @Column(length = 3)
    private String currency;
    @Column(nullable = false, length = 128)
    private String idempotencyKey;
    private Instant expiresAt;
    @Column(length = 160)
    private String paymentReference;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected Booking() { }
    public UUID getBookingId() { return bookingId; }
    public UUID getUserId() { return userId; }
    public UUID getShowId() { return showId; }
    public UUID getInventoryHoldId() { return inventoryHoldId; }
    public String getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getExpiresAt() { return expiresAt; }
    public String getPaymentReference() { return paymentReference; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void markPendingPayment(UUID holdId, BigDecimal amount, String currency, Instant expiresAt) {
        this.inventoryHoldId = holdId; this.totalAmount = amount; this.currency = currency;
        this.expiresAt = expiresAt; this.status = "PENDING_PAYMENT"; this.updatedAt = Instant.now();
    }
    public void markFailed(String status) { this.status = status; this.updatedAt = Instant.now(); }
    public void markExpired() { this.status = "EXPIRED"; this.updatedAt = Instant.now(); }
    public void markConfirmed(String paymentReference) {
        this.status = "CONFIRMED"; this.paymentReference = paymentReference; this.updatedAt = Instant.now();
    }
}
