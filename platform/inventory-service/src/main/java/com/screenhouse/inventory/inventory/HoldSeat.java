package com.screenhouse.inventory.inventory;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "hold_seat")
public class HoldSeat {
    @Id
    private UUID holdSeatId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hold_id", nullable = false)
    private SeatHold hold;
    @Column(nullable = false)
    private UUID seatId;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;
    protected HoldSeat() { }
    public HoldSeat(SeatHold hold, UUID seatId, BigDecimal price) {
        this.holdSeatId = UUID.randomUUID(); this.hold = hold; this.seatId = seatId; this.price = price;
    }
    public UUID getSeatId() { return seatId; }
    public BigDecimal getPrice() { return price; }
}
