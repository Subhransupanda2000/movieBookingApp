package com.screenhouse.showtime.schedule;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, UUID> {
    @Query("select s from Showtime s where s.status = 'SCHEDULED' " +
            "and (:movieId is null or s.movieId = :movieId) " +
            "and (:screenId is null or s.screenId = :screenId) " +
            "and s.startTime >= :fromTime and s.startTime < :toTime order by s.startTime asc")
    List<Showtime> search(@Param("movieId") UUID movieId, @Param("screenId") UUID screenId,
                          @Param("fromTime") Instant fromTime, @Param("toTime") Instant toTime);
}
