package com.screenhouse.booking.domain;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.userId = :userId and booking.idempotencyKey = :key")
    Optional<Booking> findForUpdateByUserAndKey(@Param("userId") UUID userId, @Param("key") String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.bookingId = :bookingId")
    Optional<Booking> findForUpdateById(@Param("bookingId") UUID bookingId);

    Optional<Booking> findByBookingIdAndUserId(UUID bookingId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.status = 'PENDING_PAYMENT' and booking.expiresAt <= :now order by booking.expiresAt")
    List<Booking> lockExpired(@Param("now") Instant now, Pageable pageable);
}
