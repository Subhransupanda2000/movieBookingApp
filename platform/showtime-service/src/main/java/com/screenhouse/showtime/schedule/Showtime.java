package com.screenhouse.showtime.schedule;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "showtime")
public class Showtime {
    @Id
    private UUID showId;
    @Column(nullable = false)
    private UUID movieId;
    @Column(nullable = false)
    private UUID screenId;
    @Column(nullable = false)
    private Instant startTime;
    @Column(nullable = false)
    private Instant endTime;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal basePrice;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false, length = 20)
    private String status;
    @Version
    private long version;

    protected Showtime() { }
    public UUID getShowId() { return showId; }
    public UUID getMovieId() { return movieId; }
    public UUID getScreenId() { return screenId; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
    public BigDecimal getBasePrice() { return basePrice; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public long getVersion() { return version; }
}
