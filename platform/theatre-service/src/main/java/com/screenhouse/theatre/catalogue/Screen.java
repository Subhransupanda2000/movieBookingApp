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
@Table(name = "screen")
public class Screen {
    @Id
    private UUID screenId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "theatre_id", nullable = false)
    private Theatre theatre;
    @Column(nullable = false, length = 100)
    private String screenName;
    @Column(nullable = false)
    private int capacity;
    @Column(nullable = false, length = 60)
    private String format;
    protected Screen() { }
    public UUID getScreenId() { return screenId; }
    public UUID getTheatreId() { return theatre.getTheatreId(); }
    public String getScreenName() { return screenName; }
    public int getCapacity() { return capacity; }
    public String getFormat() { return format; }
}
