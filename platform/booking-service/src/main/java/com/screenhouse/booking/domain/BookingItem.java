package com.screenhouse.booking.domain;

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
@Table(name = "booking_item")
public class BookingItem {
    @Id
    private UUID bookingItemId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;
    @Column(nullable = false)
    private UUID seatId;
    @Column(precision = 10, scale = 2)
    private BigDecimal unitPrice;
    protected BookingItem() { }
    public BookingItem(Booking booking, UUID seatId, BigDecimal unitPrice) {
        this.bookingItemId = UUID.randomUUID(); this.booking = booking; this.seatId = seatId; this.unitPrice = unitPrice;
    }
    public UUID getSeatId() { return seatId; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
}
