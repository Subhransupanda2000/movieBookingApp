package com.screenhouse.booking.application;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class BookingOrchestratorTest {
    @Test
    void duplicateSeatsAreRejectedBeforeOpeningBookingOrCallingInventory() {
        BookingStore store = mock(BookingStore.class);
        InventoryClient inventory = mock(InventoryClient.class);
        BookingOrchestrator orchestrator = new BookingOrchestrator(store, inventory,
                "unit-test-booking-internal-token-32chars");
        UUID seat = UUID.randomUUID();

        assertThrows(ResponseStatusException.class,
                () -> orchestrator.create(UUID.randomUUID(), UUID.randomUUID(), List.of(seat, seat), "idem-1"));

        verifyNoInteractions(store, inventory);
    }

    @Test
    void moreThanEightSeatsAreRejected() {
        BookingOrchestrator orchestrator = new BookingOrchestrator(mock(BookingStore.class), mock(InventoryClient.class),
                "unit-test-booking-internal-token-32chars");
        List<UUID> seats = java.util.stream.IntStream.range(0, 9).mapToObj(i -> UUID.randomUUID()).toList();
        assertThrows(ResponseStatusException.class,
                () -> orchestrator.create(UUID.randomUUID(), UUID.randomUUID(), seats, "idem-1"));
    }
}
