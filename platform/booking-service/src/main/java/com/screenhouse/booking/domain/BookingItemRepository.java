package com.screenhouse.booking.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingItemRepository extends JpaRepository<BookingItem, UUID> {
    @EntityGraph(attributePaths = "booking")
    List<BookingItem> findByBookingBookingIdOrderBySeatId(UUID bookingId);
}
