package com.screenhouse.theatre.catalogue;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TheatreRepository extends JpaRepository<Theatre, UUID> {
    List<Theatre> findByStatusAndCityIgnoreCaseOrderByNameAsc(String status, String city);
    List<Theatre> findByStatusOrderByNameAsc(String status);
}
