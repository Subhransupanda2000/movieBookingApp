package com.screenhouse.movie.catalogue;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MovieRepository extends JpaRepository<Movie, UUID> {
    @Query("select m from Movie m where m.status = 'PUBLISHED' " +
            "and (:q is null or lower(m.title) like lower(concat('%', :q, '%'))) " +
            "and (:genre is null or lower(m.genre) = lower(:genre)) " +
            "and (:language is null or lower(m.language) = lower(:language))")
    Page<Movie> search(@Param("q") String query, @Param("genre") String genre,
                       @Param("language") String language, Pageable pageable);
}
