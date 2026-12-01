package com.screenhouse.theatre.catalogue;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScreenRepository extends JpaRepository<Screen, UUID> {
    @EntityGraph(attributePaths = "theatre")
    List<Screen> findByTheatreTheatreIdOrderByScreenName(UUID theatreId);
    List<Screen> findByTheatreTheatreIdAndScreenId(UUID theatreId, UUID screenId);
}
