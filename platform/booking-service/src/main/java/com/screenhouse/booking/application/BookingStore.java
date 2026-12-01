package com.screenhouse.booking.application;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.screenhouse.booking.domain.Booking;
import com.screenhouse.booking.domain.BookingItem;
import com.screenhouse.booking.domain.BookingItemRepository;
import com.screenhouse.booking.domain.BookingRepository;
import com.screenhouse.shared.eventing.OutboxStore;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingStore {
    private final BookingRepository bookings;
    private final BookingItemRepository items;
    private final JdbcTemplate jdbc;
    private final OutboxStore outbox;
    public BookingStore(BookingRepository bookings, BookingItemRepository items, JdbcTemplate jdbc, OutboxStore outbox) {
        this.bookings = bookings; this.items = items; this.jdbc = jdbc; this.outbox = outbox;
    }

    @Transactional
    public StartResult begin(UUID userId, UUID showId, List<UUID> seatIds, String idempotencyKey) {
        UUID candidateId = UUID.randomUUID();
        Instant now = databaseNow();
        jdbc.update("""
                INSERT INTO booking (booking_id,user_id,show_id,status,idempotency_key,created_at,updated_at)
                VALUES (?, ?, ?, 'CREATING', ?, ?, ?)
                ON CONFLICT (user_id,idempotency_key) DO NOTHING
                """, candidateId, userId, showId, idempotencyKey, Timestamp.from(now), Timestamp.from(now));
        Booking booking = bookings.findForUpdateByUserAndKey(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Could not persist booking idempotency record"));
        List<BookingItem> savedItems = items.findByBookingBookingIdOrderBySeatId(booking.getBookingId());
        Set<UUID> requested = new HashSet<>(seatIds);
        if (!booking.getShowId().equals(showId) || (!savedItems.isEmpty() &&
                !savedItems.stream().map(BookingItem::getSeatId).collect(java.util.stream.Collectors.toSet()).equals(requested)))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another booking request");
        boolean created = booking.getBookingId().equals(candidateId);
        if (created) items.saveAll(seatIds.stream().map(seatId -> new BookingItem(booking, seatId, null)).toList());
        return new StartResult(booking.getBookingId(), booking.getUserId(), booking.getShowId(), booking.getStatus(), created, savedItems);
    }

    @Transactional
    public BookingView completeHold(UUID bookingId, InventoryHold hold) {
        Booking booking = bookings.findForUpdateById(bookingId).orElseThrow();
        if ("PENDING_PAYMENT".equals(booking.getStatus())) return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
        if (!"CREATING".equals(booking.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is no longer being created");
        List<BookingItem> bookingItems = items.findByBookingBookingIdOrderBySeatId(bookingId);
        var prices = hold.seats().stream().collect(java.util.stream.Collectors.toMap(InventorySeat::seatId, InventorySeat::price));
        if (prices.size() != bookingItems.size() || bookingItems.stream().anyMatch(item -> !prices.containsKey(item.getSeatId())))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Inventory returned a different seat selection");
        bookingItems.forEach(item -> item.setUnitPrice(prices.get(item.getSeatId())));
        items.saveAll(bookingItems);
        booking.markPendingPayment(hold.holdId(), hold.totalAmount(), hold.currency(), hold.expiresAt());
        bookings.save(booking);
        Map<String, Object> eventData = Map.of("bookingId", bookingId, "userId", booking.getUserId(), "showId", booking.getShowId(),
                "holdId", hold.holdId(), "status", "PENDING_PAYMENT", "totalAmount", hold.totalAmount(), "currency", hold.currency(),
                "expiresAt", hold.expiresAt(), "seatIds", bookingItems.stream().map(item -> item.getSeatId().toString()).toList());
        outbox.append("booking-created", bookingId.toString(), "booking.created", bookingId.toString(), eventData);
        outbox.append("seat-reserved", bookingId.toString(), "seat.reserved", bookingId.toString(), eventData);
        return view(booking, bookingItems);
    }

    @Transactional
    public void failCreation(UUID bookingId) {
        bookings.findForUpdateById(bookingId).ifPresent(booking -> {
            if ("CREATING".equals(booking.getStatus())) {
                booking.markFailed("FAILED");
                bookings.save(booking);
                outbox.append("booking-cancelled", bookingId.toString(), "booking.creation_failed", bookingId.toString(),
                        Map.of("bookingId", bookingId, "userId", booking.getUserId(), "showId", booking.getShowId(), "status", "FAILED"));
            }
        });
    }

    @Transactional(readOnly = true)
    public BookingView getOwned(UUID bookingId, UUID userId) {
        Booking booking = bookings.findByBookingIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
    }

    @Transactional(readOnly = true)
    public BookingView getInternal(UUID bookingId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
    }

    @Transactional
    public BookingView markPaid(UUID bookingId, String paymentReference) {
        Booking booking = bookings.findForUpdateById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if ("CONFIRMED".equals(booking.getStatus())) {
            if (!paymentReference.equals(booking.getPaymentReference())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking was confirmed by another payment");
        } else if ("PENDING_PAYMENT".equals(booking.getStatus())) {
            booking.markConfirmed(paymentReference);
            bookings.save(booking);
            outbox.append("booking-confirmed", bookingId.toString(), "booking.confirmed", bookingId.toString(),
                    Map.of("bookingId", bookingId, "userId", booking.getUserId(), "showId", booking.getShowId(),
                            "paymentReference", paymentReference, "totalAmount", booking.getTotalAmount(), "currency", booking.getCurrency()));
        } else throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not awaiting payment");
        return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
    }

    @Transactional
    public BookingView markPaymentFailed(UUID bookingId) {
        Booking booking = bookings.findForUpdateById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if ("FAILED".equals(booking.getStatus()) || "EXPIRED".equals(booking.getStatus()))
            return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
        if (!"PENDING_PAYMENT".equals(booking.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking is not awaiting payment");
        booking.markFailed("FAILED");
        bookings.save(booking);
        outbox.append("booking-cancelled", bookingId.toString(), "booking.payment_failed", bookingId.toString(),
                Map.of("bookingId", bookingId, "userId", booking.getUserId(), "showId", booking.getShowId(), "status", "FAILED"));
        return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
    }

    @Transactional
    public BookingView markExpired(UUID bookingId) {
        Booking booking = bookings.findForUpdateById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if ("PENDING_PAYMENT".equals(booking.getStatus())) {
            booking.markExpired();
            bookings.save(booking);
            outbox.append("booking-cancelled", bookingId.toString(), "booking.expired", bookingId.toString(),
                    Map.of("bookingId", bookingId, "userId", booking.getUserId(), "showId", booking.getShowId(), "status", "EXPIRED"));
        }
        return view(booking, items.findByBookingBookingIdOrderBySeatId(bookingId));
    }

    @Transactional
    public int expireDueBookings() {
        List<Booking> expired = bookings.lockExpired(databaseNow(), PageRequest.of(0, 100));
        expired.forEach(booking -> {
            booking.markExpired();
            outbox.append("booking-cancelled", booking.getBookingId().toString(), "booking.expired", booking.getBookingId().toString(),
                    Map.of("bookingId", booking.getBookingId(), "userId", booking.getUserId(), "showId", booking.getShowId(), "status", "EXPIRED"));
        });
        bookings.saveAll(expired);
        return expired.size();
    }

    private BookingView view(Booking booking, List<BookingItem> bookingItems) {
        return new BookingView(booking.getBookingId(), booking.getUserId(), booking.getShowId(), booking.getStatus(),
                booking.getInventoryHoldId(), booking.getTotalAmount(), booking.getCurrency(), booking.getExpiresAt(),
                booking.getPaymentReference(), bookingItems.stream().map(item -> new BookingLine(item.getSeatId(), item.getUnitPrice())).toList(),
                booking.getCreatedAt(), booking.getUpdatedAt());
    }

    private Instant databaseNow() { return jdbc.queryForObject("select now()", (rs, row) -> rs.getTimestamp(1).toInstant()); }
    public record StartResult(UUID bookingId, UUID userId, UUID showId, String status, boolean created, List<BookingItem> items) { }
    public record InventorySeat(UUID seatId, BigDecimal price) { }
    public record InventoryHold(UUID holdId, UUID showId, String status, Instant expiresAt, BigDecimal totalAmount, String currency, List<InventorySeat> seats) { }
    public record BookingLine(UUID seatId, BigDecimal unitPrice) { }
    public record BookingView(UUID bookingId, UUID userId, UUID showId, String status, UUID inventoryHoldId,
                              BigDecimal totalAmount, String currency, Instant expiresAt, String paymentReference,
                              List<BookingLine> seats, Instant createdAt, Instant updatedAt) { }
}
