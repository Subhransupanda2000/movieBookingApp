package com.screenhouse.inventory.inventory;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowSeatRepository extends JpaRepository<ShowSeat, UUID> {
    List<ShowSeat> findByShowIdOrderBySeatId(UUID showId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select seat from ShowSeat seat where seat.showId = :showId and seat.seatId in :seatIds order by seat.seatId")
    List<ShowSeat> lockSeats(@Param("showId") UUID showId, @Param("seatIds") Collection<UUID> seatIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ShowSeat> findByHoldIdAndStatus(UUID holdId, String status);
}
