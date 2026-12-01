package com.screenhouse.inventory.inventory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "show_seat")
public class ShowSeat {
    @Id
    private UUID inventorySeatId;
    @Column(nullable = false)
    private UUID showId;
    @Column(nullable = false)
    private UUID seatId;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;
    @Column(nullable = false, length = 3)
    private String currency;
    private UUID holdId;
    private Instant holdExpiresAt;
    @Version
    private long version;

    protected ShowSeat() { }
    public UUID getSeatId() { return seatId; }
    public UUID getShowId() { return showId; }
    public String getStatus() { return status; }
    public BigDecimal getPrice() { return price; }
    public String getCurrency() { return currency; }
    public UUID getHoldId() { return holdId; }
    public Instant getHoldExpiresAt() { return holdExpiresAt; }
    public long getVersion() { return version; }

    public boolean availableAt(Instant now) { return "AVAILABLE".equals(status) || ("HELD".equals(status) && holdExpiresAt != null && !holdExpiresAt.isAfter(now)); }
    public void hold(UUID holdId, Instant expiresAt) { this.status = "HELD"; this.holdId = holdId; this.holdExpiresAt = expiresAt; }
    public void release() { this.status = "AVAILABLE"; this.holdId = null; this.holdExpiresAt = null; }
    public void confirm() { this.status = "BOOKED"; this.holdExpiresAt = null; }
}
