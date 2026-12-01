package com.screenhouse.inventory.inventory;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryService {
    private final ShowSeatRepository seats;
    private final SeatHoldRepository holds;
    private final HoldSeatRepository holdSeats;
    private final JdbcTemplate jdbc;
    private final SeatAvailabilityReader availabilityReader;
    private final SeatAvailabilityCache availabilityCache;
    private final long holdTtlSeconds;

    public InventoryService(ShowSeatRepository seats, SeatHoldRepository holds, HoldSeatRepository holdSeats,
                            JdbcTemplate jdbc, SeatAvailabilityReader availabilityReader, SeatAvailabilityCache availabilityCache,
                            @Value("${inventory.hold-ttl:PT5M}") java.time.Duration holdTtl) {
        this.seats = seats; this.holds = holds; this.holdSeats = holdSeats; this.jdbc = jdbc;
        this.availabilityReader = availabilityReader; this.availabilityCache = availabilityCache;
        this.holdTtlSeconds = holdTtl.toSeconds();
        if (holdTtlSeconds < 30) throw new IllegalArgumentException("inventory hold TTL must be at least 30 seconds");
    }

    public List<SeatAvailability> availability(UUID showId) {
        return availabilityCache.getOrLoad(showId, () -> availabilityReader.load(showId));
    }

    @Transactional
    public HoldResult createHold(UUID userId, UUID showId, List<UUID> requestedSeatIds, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must contain 1 to 128 characters");
        if (requestedSeatIds == null || requestedSeatIds.isEmpty() || requestedSeatIds.size() > 8)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select between 1 and 8 seats");
        Set<UUID> uniqueSeatIds = new HashSet<>(requestedSeatIds);
        if (uniqueSeatIds.size() != requestedSeatIds.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A seat can only appear once in a hold request");

        Instant now = databaseNow();
        UUID proposedHoldId = UUID.randomUUID();
        Instant expiry = now.plusSeconds(holdTtlSeconds);
        jdbc.update("""
                INSERT INTO seat_hold (hold_id, show_id, user_id, idempotency_key, status, currency, expires_at, created_at)
                VALUES (?, ?, ?, ?, 'HELD', 'USD', ?, ?)
                ON CONFLICT (user_id, idempotency_key) DO NOTHING
                """, proposedHoldId, showId, userId, idempotencyKey, Timestamp.from(expiry), Timestamp.from(now));

        SeatHold hold = holds.findForUpdateByUserAndKey(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Could not persist idempotency record"));
        List<HoldSeat> savedSelection = holdSeats.findByHoldHoldIdOrderBySeatId(hold.getHoldId());
        if (!hold.getShowId().equals(showId) || (!savedSelection.isEmpty() &&
                !savedSelection.stream().map(HoldSeat::getSeatId).collect(java.util.stream.Collectors.toSet()).equals(uniqueSeatIds)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another hold request");
        if (!hold.getHoldId().equals(proposedHoldId)) {
            expireIfNeeded(hold, now);
            return new HoldResult(toResponse(hold, savedSelection), false);
        }

        List<ShowSeat> locked = seats.lockSeats(showId, uniqueSeatIds.stream().sorted().toList());
        if (locked.size() != uniqueSeatIds.size())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "One or more seats do not belong to this show");
        for (ShowSeat seat : locked) {
            if (!seat.availableAt(now)) throw new ResponseStatusException(HttpStatus.CONFLICT, "One or more seats are no longer available");
            if ("HELD".equals(seat.getStatus())) seat.release();
        }
        locked.forEach(seat -> seat.hold(hold.getHoldId(), expiry));
        seats.saveAll(locked);
        List<HoldSeat> selection = locked.stream().map(seat -> new HoldSeat(hold, seat.getSeatId(), seat.getPrice())).toList();
        holdSeats.saveAll(selection);
        evictAvailabilityAfterCommit(showId);
        return new HoldResult(toResponse(hold, selection), true);
    }

    @Transactional
    public HoldResponse confirm(UUID holdId) {
        SeatHold hold = holds.findForUpdateById(holdId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hold not found"));
        Instant now = databaseNow();
        expireIfNeeded(hold, now);
        if ("CONFIRMED".equals(hold.getStatus())) return toResponse(hold, holdSeats.findByHoldHoldIdOrderBySeatId(holdId));
        if (!"HELD".equals(hold.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Hold is no longer active");
        List<ShowSeat> locked = seats.findByHoldIdAndStatus(holdId, "HELD");
        List<HoldSeat> selection = holdSeats.findByHoldHoldIdOrderBySeatId(holdId);
        if (locked.isEmpty() || locked.size() != selection.size())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Held seats are no longer available");
        locked.forEach(ShowSeat::confirm);
        seats.saveAll(locked);
        hold.setStatus("CONFIRMED");
        evictAvailabilityAfterCommit(hold.getShowId());
        return toResponse(hold, selection);
    }

    @Transactional
    public HoldResponse release(UUID holdId) {
        SeatHold hold = holds.findForUpdateById(holdId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hold not found"));
        if ("CONFIRMED".equals(hold.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "A confirmed booking must be cancelled through booking service");
        if ("HELD".equals(hold.getStatus())) releaseLocked(hold, "RELEASED");
        return toResponse(hold, holdSeats.findByHoldHoldIdOrderBySeatId(holdId));
    }

    @Transactional
    public int expireDueHolds() {
        List<SeatHold> expired = holds.lockExpired(databaseNow(), PageRequest.of(0, 100));
        for (SeatHold hold : expired) releaseLocked(hold, "EXPIRED");
        return expired.size();
    }

    private void expireIfNeeded(SeatHold hold, Instant now) {
        if ("HELD".equals(hold.getStatus()) && !hold.getExpiresAt().isAfter(now)) releaseLocked(hold, "EXPIRED");
    }

    private void releaseLocked(SeatHold hold, String newStatus) {
        List<ShowSeat> locked = seats.findByHoldIdAndStatus(hold.getHoldId(), "HELD");
        locked.forEach(ShowSeat::release);
        seats.saveAll(locked);
        hold.setStatus(newStatus);
        evictAvailabilityAfterCommit(hold.getShowId());
    }

    private void evictAvailabilityAfterCommit(UUID showId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    availabilityCache.evict(showId);
                }
            });
        } else {
            availabilityCache.evict(showId);
        }
    }

    private HoldResponse toResponse(SeatHold hold, List<HoldSeat> selection) {
        List<SeatPrice> details = selection.stream().map(seat -> new SeatPrice(seat.getSeatId(), seat.getPrice())).toList();
        BigDecimal total = details.stream().map(SeatPrice::price).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new HoldResponse(hold.getHoldId(), hold.getShowId(), hold.getStatus(), hold.getExpiresAt(), total, hold.getCurrency(), details);
    }

    private Instant databaseNow() {
        return jdbc.queryForObject("select now()", (result, row) -> result.getTimestamp(1).toInstant());
    }

    public record SeatAvailability(UUID seatId, String status, BigDecimal price, String currency, Instant holdExpiresAt) { }
    public record SeatPrice(UUID seatId, BigDecimal price) { }
    public record HoldResponse(UUID holdId, UUID showId, String status, Instant expiresAt, BigDecimal totalAmount, String currency, List<SeatPrice> seats) { }
    public record HoldResult(HoldResponse hold, boolean created) { }
}
