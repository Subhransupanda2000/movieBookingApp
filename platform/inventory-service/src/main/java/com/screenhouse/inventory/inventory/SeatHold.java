package com.screenhouse.inventory.inventory;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "seat_hold")
public class SeatHold {
    @Id
    private UUID holdId;
    @Column(nullable = false)
    private UUID showId;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false, length = 128)
    private String idempotencyKey;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false)
    private Instant expiresAt;
    @Column(nullable = false)
    private Instant createdAt;

    protected SeatHold() { }
    public UUID getHoldId() { return holdId; }
    public UUID getShowId() { return showId; }
    public UUID getUserId() { return userId; }
    public String getStatus() { return status; }
    public String getCurrency() { return currency; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setStatus(String status) { this.status = status; }
}
