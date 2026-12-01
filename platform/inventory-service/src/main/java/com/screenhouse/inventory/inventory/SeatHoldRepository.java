package com.screenhouse.inventory.inventory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatHoldRepository extends JpaRepository<SeatHold, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select hold from SeatHold hold where hold.userId = :userId and hold.idempotencyKey = :key")
    Optional<SeatHold> findForUpdateByUserAndKey(@Param("userId") UUID userId, @Param("key") String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select hold from SeatHold hold where hold.holdId = :holdId")
    Optional<SeatHold> findForUpdateById(@Param("holdId") UUID holdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select hold from SeatHold hold where hold.status = 'HELD' and hold.expiresAt <= :now order by hold.expiresAt")
    List<SeatHold> lockExpired(@Param("now") Instant now, Pageable pageable);
}
