package com.screenhouse.inventory.inventory;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class InventoryServiceTest {
    @Test
    void duplicateSeatIdsAreRejectedBeforeDatabaseCoordination() {
        ShowSeatRepository seats = mock(ShowSeatRepository.class);
        SeatHoldRepository holds = mock(SeatHoldRepository.class);
        HoldSeatRepository holdSeats = mock(HoldSeatRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        InventoryService service = new InventoryService(seats, holds, holdSeats, jdbc,
                mock(SeatAvailabilityReader.class), mock(SeatAvailabilityCache.class), Duration.ofMinutes(5));
        UUID userId = UUID.randomUUID();
        UUID showId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();

        assertThrows(ResponseStatusException.class,
                () -> service.createHold(userId, showId, List.of(seatId, seatId), "idem-123"));

        verifyNoInteractions(seats, holds, holdSeats, jdbc);
    }

    @Test
    void requestCannotHoldMoreThanEightSeats() {
        InventoryService service = new InventoryService(mock(ShowSeatRepository.class), mock(SeatHoldRepository.class),
                mock(HoldSeatRepository.class), mock(JdbcTemplate.class), mock(SeatAvailabilityReader.class),
                mock(SeatAvailabilityCache.class), Duration.ofMinutes(5));
        List<UUID> nineSeats = java.util.stream.IntStream.range(0, 9).mapToObj(i -> UUID.randomUUID()).toList();

        assertThrows(ResponseStatusException.class,
                () -> service.createHold(UUID.randomUUID(), UUID.randomUUID(), nineSeats, "idem-123"));
    }
}
