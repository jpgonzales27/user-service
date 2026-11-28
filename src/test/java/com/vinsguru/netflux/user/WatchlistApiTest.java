package com.vinsguru.netflux.user;

import com.vinsguru.netflux.user.dto.AddWatchlistRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@AutoConfigureRestTestClient
@Sql(scripts = {"/sql/insert-users.sql", "/sql/insert-watchlist.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/delete-all.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class WatchlistApiTest {

    private static final String USER_ID_HEADER = "X-User-Id";

    @Autowired
    RestTestClient restTestClient;

    @Test
    @DisplayName("Should return movieIds in insertion order")
    void shouldReturnWatchlistInInsertionOrder() {
        assertThat(getWatchlist(1L)).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should return empty list when user has no watchlist entries")
    void shouldReturnEmptyWatchlist() {
        assertThat(getWatchlist(2L)).isEmpty();
    }

    @Test
    @DisplayName("Should add movie to watchlist")
    void shouldAddMovie() {
        addMovie(2L, 500L);

        assertThat(getWatchlist(2L)).containsExactly(500L);
    }

    @Test
    @DisplayName("Should return 201 without creating a duplicate when movie already in watchlist")
    void shouldIgnoreDuplicateMovie() {
        addMovie(1L, 100L);

        assertThat(getWatchlist(1L)).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should return 400 ProblemDetail when movieId is invalid")
    void shouldReturn400WhenMovieIdInvalid() {
        var problem = restTestClient.post()
                .uri("/api/users/watchlist")
                .header(USER_ID_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new AddWatchlistRequest(-5L))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("Should return 400 ProblemDetail when movieId is missing")
    void shouldReturn400WhenMovieIdMissing() {
        var problem = restTestClient.post()
                .uri("/api/users/watchlist")
                .header(USER_ID_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new AddWatchlistRequest(null))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("Should remove movie from watchlist")
    void shouldRemoveMovie() {
        removeMovie(1L, 100L);

        assertThat(getWatchlist(1L)).containsExactly(300L, 200L);
    }

    @Test
    @DisplayName("Should return 204 when removing a movie not in watchlist")
    void shouldReturn204WhenRemovingAbsentMovie() {
        removeMovie(1L, 999L);

        assertThat(getWatchlist(1L)).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should return 400 ProblemDetail when X-User-Id header is missing")
    void shouldReturn400WhenUserIdHeaderMissing() {
        var problem = restTestClient.get()
                .uri("/api/users/watchlist")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("Should return 400 ProblemDetail when X-User-Id header is not numeric")
    void shouldReturn400WhenUserIdHeaderNotNumeric() {
        var problem = restTestClient.get()
                .uri("/api/users/watchlist")
                .header(USER_ID_HEADER, "abc")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(400);
    }

    private List<Long> getWatchlist(Long userId) {
        return restTestClient.get()
                .uri("/api/users/watchlist")
                .header(USER_ID_HEADER, String.valueOf(userId))
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Long>>() {})
                .returnResult()
                .getResponseBody();
    }

    private void addMovie(Long userId, Long movieId) {
        restTestClient.post()
                .uri("/api/users/watchlist")
                .header(USER_ID_HEADER, String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new AddWatchlistRequest(movieId))
                .exchange()
                .expectStatus().isCreated();
    }

    private void removeMovie(Long userId, Long movieId) {
        restTestClient.delete()
                .uri("/api/users/watchlist/{movieId}", movieId)
                .header(USER_ID_HEADER, String.valueOf(userId))
                .exchange()
                .expectStatus().isNoContent();
    }
}
