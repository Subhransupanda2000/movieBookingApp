package com.screenhouse.movie.catalogue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MovieControllerTest {
    @Test
    void listNormalizesBlankFiltersAndReturnsPageMetadata() {
        MovieRepository repository = mock(MovieRepository.class);
        when(repository.search(isNull(), isNull(), isNull(), eq(PageRequest.of(0, 20,
                org.springframework.data.domain.Sort.by("title"))))).thenReturn(new PageImpl<>(List.of()));
        MovieController controller = new MovieController(repository);

        MovieController.MoviePage result = controller.list(" ", null, "", 0, 20);

        assertEquals(0, result.totalElements());
        verify(repository).search(isNull(), isNull(), isNull(), eq(PageRequest.of(0, 20,
                org.springframework.data.domain.Sort.by("title"))));
    }

    @Test
    void listRejectsUnboundedPageSize() {
        MovieController controller = new MovieController(mock(MovieRepository.class));
        assertThrows(ResponseStatusException.class, () -> controller.list(null, null, null, 0, 101));
    }
}
