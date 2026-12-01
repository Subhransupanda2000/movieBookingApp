package com.screenhouse.inventory.inventory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SeatAvailabilityReader {
    private final ShowSeatRepository seats;
    private final JdbcTemplate jdbc;

    public SeatAvailabilityReader(ShowSeatRepository seats, JdbcTemplate jdbc) {
        this.seats = seats;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<InventoryService.SeatAvailability> load(UUID showId) {
        Instant now = jdbc.queryForObject("select now()", (result, row) -> result.getTimestamp(1).toInstant());
        return seats.findByShowIdOrderBySeatId(showId).stream()
                .map(seat -> new InventoryService.SeatAvailability(seat.getSeatId(),
                        seat.availableAt(now) ? "AVAILABLE" : seat.getStatus(), seat.getPrice(), seat.getCurrency(),
                        "HELD".equals(seat.getStatus()) && seat.getHoldExpiresAt() != null && seat.getHoldExpiresAt().isAfter(now)
                                ? seat.getHoldExpiresAt() : null))
                .toList();
    }
}
