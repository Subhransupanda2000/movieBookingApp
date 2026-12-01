package com.screenhouse.showtime.schedule;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class ShowtimeControllerTest {
    @Test
    void listRejectsTimeWindowsLongerThanThirtyOneDays() {
        ShowtimeController controller = new ShowtimeController(mock(ShowtimeRepository.class));
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        assertThrows(ResponseStatusException.class,
                () -> controller.list(null, null, from, from.plus(32, ChronoUnit.DAYS)));
    }
}
