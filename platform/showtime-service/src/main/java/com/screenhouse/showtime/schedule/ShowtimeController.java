package com.screenhouse.showtime.schedule;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/shows")
public class ShowtimeController {
    private final ShowtimeRepository shows;
    public ShowtimeController(ShowtimeRepository shows) { this.shows = shows; }

    @GetMapping
    List<Showtime> list(@RequestParam(required = false) UUID movieId,
                        @RequestParam(required = false) UUID screenId,
                        @RequestParam(required = false) Instant from,
                        @RequestParam(required = false) Instant to) {
        Instant fromTime = from == null ? Instant.now() : from;
        Instant toTime = to == null ? fromTime.plus(Duration.ofDays(7)) : to;
        if (!toTime.isAfter(fromTime) || Duration.between(fromTime, toTime).compareTo(Duration.ofDays(31)) > 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "time window must be positive and no longer than 31 days");
        return shows.search(movieId, screenId, fromTime, toTime);
    }

    @GetMapping("/{showId}")
    Showtime get(@PathVariable UUID showId) {
        return shows.findById(showId).filter(show -> "SCHEDULED".equals(show.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Showtime not found"));
    }
}
