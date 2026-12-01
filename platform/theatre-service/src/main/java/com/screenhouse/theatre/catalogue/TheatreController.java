package com.screenhouse.theatre.catalogue;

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
@RequestMapping("/api/v1/theatres")
public class TheatreController {
    private final TheatreRepository theatres;
    private final ScreenRepository screens;
    private final SeatRepository seats;
    public TheatreController(TheatreRepository theatres, ScreenRepository screens, SeatRepository seats) {
        this.theatres = theatres; this.screens = screens; this.seats = seats;
    }

    @GetMapping
    List<Theatre> list(@RequestParam(required = false) String city) {
        return city == null || city.isBlank() ? theatres.findByStatusOrderByNameAsc("ACTIVE")
                : theatres.findByStatusAndCityIgnoreCaseOrderByNameAsc("ACTIVE", city.trim());
    }

    @GetMapping("/{theatreId}")
    Theatre get(@PathVariable UUID theatreId) {
        return theatres.findById(theatreId).filter(t -> "ACTIVE".equals(t.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Theatre not found"));
    }

    @GetMapping("/{theatreId}/screens")
    List<Screen> screens(@PathVariable UUID theatreId) {
        get(theatreId);
        return screens.findByTheatreTheatreIdOrderByScreenName(theatreId);
    }

    @GetMapping("/{theatreId}/screens/{screenId}/seats")
    List<Seat> seats(@PathVariable UUID theatreId, @PathVariable UUID screenId) {
        get(theatreId);
        if (screens.findByTheatreTheatreIdAndScreenId(theatreId, screenId).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Screen not found in this theatre");
        return seats.findByScreenScreenIdOrderByRowLabelAscSeatNumberAsc(screenId);
    }
}
