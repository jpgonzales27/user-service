package com.vinsguru.netflux.user;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.vinsguru.netflux.user.dto.AddWatchlistRequest;
import com.vinsguru.netflux.user.service.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@AutoConfigureRestTestClient
@Sql(scripts = {"/sql/insert-users.sql", "/sql/insert-watchlist.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = "/sql/delete-all.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class WatchlistApiTest {

    private static final String ISSUER = "user-service";

    @Autowired
    RestTestClient restTestClient;

    @Autowired
    TokenService tokenService;

    @Autowired
    JwtEncoder jwtEncoder;

    @Test
    @DisplayName("Should return movieIds in insertion order")
    void shouldReturnWatchlistInInsertionOrder() {
        assertThat(getWatchlist(tokenFor(1L))).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should return empty list when user has no watchlist entries")
    void shouldReturnEmptyWatchlist() {
        assertThat(getWatchlist(tokenFor(2L))).isEmpty();
    }

    @Test
    @DisplayName("Should add movie to watchlist")
    void shouldAddMovie() {
        var token = tokenFor(2L);

        addMovie(token, 500L);

        assertThat(getWatchlist(token)).containsExactly(500L);
    }

    @Test
    @DisplayName("Should return 201 without creating a duplicate when movie already in watchlist")
    void shouldIgnoreDuplicateMovie() {
        var token = tokenFor(1L);

        addMovie(token, 100L);

        assertThat(getWatchlist(token)).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should return 400 ProblemDetail when movieId is invalid")
    void shouldReturn400WhenMovieIdInvalid() {
        var problem = restTestClient.post()
                .uri("/api/users/watchlist")
                .headers(headers -> headers.setBearerAuth(tokenFor(1L)))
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
                .headers(headers -> headers.setBearerAuth(tokenFor(1L)))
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
        var token = tokenFor(1L);

        removeMovie(token, 100L);

        assertThat(getWatchlist(token)).containsExactly(300L, 200L);
    }

    @Test
    @DisplayName("Should return 204 when removing a movie not in watchlist")
    void shouldReturn204WhenRemovingAbsentMovie() {
        var token = tokenFor(1L);

        removeMovie(token, 999L);

        assertThat(getWatchlist(token)).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should use the token subject and ignore the X-User-Id header")
    void shouldIgnoreUserIdHeader() {
        var movieIds = restTestClient.get()
                .uri("/api/users/watchlist")
                .headers(headers -> headers.setBearerAuth(tokenFor(1L)))
                .header("X-User-Id", "2")
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Long>>() {})
                .returnResult()
                .getResponseBody();

        assertThat(movieIds).containsExactly(300L, 100L, 200L);
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail with WWW-Authenticate header when token is missing")
    void shouldReturn401WhenTokenMissing() {
        var problem = restTestClient.get()
                .uri("/api/users/watchlist")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists(HttpHeaders.WWW_AUTHENTICATE)
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(401);
        assertThat(problem.getTitle()).isEqualTo("Unauthorized");
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail when token is malformed")
    void shouldReturn401WhenTokenMalformed() {
        assertUnauthorized("not-a-jwt");
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail when token is signed with a different key")
    void shouldReturn401WhenSignatureInvalid() {
        var now = Instant.now();
        var claims = claims("1", ISSUER, now, now.plus(Duration.ofHours(1)));

        assertUnauthorized(encode(foreignEncoder(), claims));
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail when token is expired")
    void shouldReturn401WhenTokenExpired() {
        var now = Instant.now();
        var claims = claims("1", ISSUER, now.minus(Duration.ofHours(2)), now.minus(Duration.ofHours(1)));

        assertUnauthorized(encode(jwtEncoder, claims));
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail when token issuer is wrong")
    void shouldReturn401WhenIssuerWrong() {
        var now = Instant.now();
        var claims = claims("1", "other-service", now, now.plus(Duration.ofHours(1)));

        assertUnauthorized(encode(jwtEncoder, claims));
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail when token subject is not numeric")
    void shouldReturn401WhenSubjectNotNumeric() {
        var now = Instant.now();
        var claims = claims("abc", ISSUER, now, now.plus(Duration.ofHours(1)));

        assertUnauthorized(encode(jwtEncoder, claims));
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail when token user does not exist")
    void shouldReturn401WhenUserDoesNotExist() {
        assertUnauthorized(tokenFor(99L));
    }

    @Test
    @DisplayName("Should return 401 ProblemDetail for any other endpoint without a token")
    void shouldReturn401ForOtherEndpointWithoutToken() {
        var problem = restTestClient.get()
                .uri("/api/users/other")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(401);
    }

    private String tokenFor(Long userId) {
        return tokenService.generateToken(userId);
    }

    private JwtClaimsSet claims(String subject, String issuer, Instant issuedAt, Instant expiresAt) {
        return JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(subject)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
    }

    private String encode(JwtEncoder encoder, JwtClaimsSet claims) {
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims))
                .getTokenValue();
    }

    private JwtEncoder foreignEncoder() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var keyPair = generator.generateKeyPair();
            var rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey(keyPair.getPrivate())
                    .build();
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsaKey)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("RSA algorithm not available", ex);
        }
    }

    private void assertUnauthorized(String token) {
        var problem = restTestClient.get()
                .uri("/api/users/watchlist")
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(ProblemDetail.class)
                .returnResult()
                .getResponseBody();

        assertThat(problem.getStatus()).isEqualTo(401);
        assertThat(problem.getDetail()).isEqualTo("Invalid or missing access token");
    }

    private List<Long> getWatchlist(String token) {
        return restTestClient.get()
                .uri("/api/users/watchlist")
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<List<Long>>() {})
                .returnResult()
                .getResponseBody();
    }

    private void addMovie(String token, Long movieId) {
        restTestClient.post()
                .uri("/api/users/watchlist")
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new AddWatchlistRequest(movieId))
                .exchange()
                .expectStatus().isCreated();
    }

    private void removeMovie(String token, Long movieId) {
        restTestClient.delete()
                .uri("/api/users/watchlist/{movieId}", movieId)
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectStatus().isNoContent();
    }
}
