package com.screenhouse.theatre.catalogue;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "seat")
public class Seat {
    @Id
    private UUID seatId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "screen_id", nullable = false)
    private Screen screen;
    @Column(nullable = false, length = 5)
    private String rowLabel;
    @Column(nullable = false)
    private int seatNumber;
    @Column(nullable = false, length = 30)
    private String seatType;
    protected Seat() { }
    public UUID getSeatId() { return seatId; }
    public UUID getScreenId() { return screen.getScreenId(); }
    public String getRowLabel() { return rowLabel; }
    public int getSeatNumber() { return seatNumber; }
    public String getSeatType() { return seatType; }
}
