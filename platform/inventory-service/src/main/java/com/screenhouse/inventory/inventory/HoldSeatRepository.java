package com.screenhouse.inventory.inventory;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HoldSeatRepository extends JpaRepository<HoldSeat, UUID> {
    @EntityGraph(attributePaths = "hold")
    List<HoldSeat> findByHoldHoldIdOrderBySeatId(UUID holdId);
}
