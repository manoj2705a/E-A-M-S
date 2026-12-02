package eams.backend.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    // 64-byte (512-bit) test-only Base64 secret so HS256/HS384/HS512 rejection can all be tested with the same key
    private static final String TEST_SECRET_BASE64 = Base64.getEncoder().encodeToString(
            "test-only-64-byte-hmac-signing-key-material-for-unit-tests-2026!!".getBytes(StandardCharsets.UTF_8)
    );
    private static final String OTHER_SECRET_BASE64 = Base64.getEncoder().encodeToString(
            "different-test-only-64-byte-hmac-signing-key-for-mismatch-tests!!".getBytes(StandardCharsets.UTF_8)
    );
    private static final long ONE_HOUR_MS = 3_600_000L;
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-01T12:00:00Z");

    private JwtService createService(Clock clock) {
        return new JwtService(TEST_SECRET_BASE64, ONE_HOUR_MS, clock);
    }

    @Test
    void shouldRejectNullBlankInvalidBase64AndWeakSecretsWithoutLeakingSecret() {
        String shortSecret = Base64.getEncoder().encodeToString("too-short-secret".getBytes(StandardCharsets.UTF_8));
        String invalidBase64 = "not!valid!base64*secret";

        assertThatThrownBy(() -> new JwtService(null, ONE_HOUR_MS, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new JwtService("   ", ONE_HOUR_MS, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new JwtService(invalidBase64, ONE_HOUR_MS, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(invalidBase64));

        assertThatThrownBy(() -> new JwtService(shortSecret, ONE_HOUR_MS, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(shortSecret));
    }

    @Test
    void shouldRejectInvalidExpirationConfiguration() {
        assertThatThrownBy(() -> new JwtService(TEST_SECRET_BASE64, 0L, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new JwtService(TEST_SECRET_BASE64, -5000L, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new JwtService(TEST_SECRET_BASE64, 999L, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldGenerateValidHs256TokenWithSafeClaimsAndExtractIdentityAndExpiration() {
        MutableClock clock = new MutableClock(FIXED_INSTANT);
        JwtService jwtService = createService(clock);

        String token = jwtService.generateToken("EMP-SAMPLE-001");

        assertThat(token).isNotBlank();
        assertThat(token.split("\\.")).hasSize(3);
        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractEmployeeId(token)).isEqualTo("EMP-SAMPLE-001");
        assertThat(jwtService.extractExpiration(token)).isEqualTo(FIXED_INSTANT.plusMillis(ONE_HOUR_MS));

        Claims claims = jwtService.parseAndValidateClaims(token);
        assertThat(claims.getSubject()).isEqualTo("EMP-SAMPLE-001");
        assertThat(claims.getId()).isNotBlank();
        assertThat(claims.getIssuedAt()).isEqualTo(Date.from(FIXED_INSTANT));
        assertThat(claims.getExpiration()).isEqualTo(Date.from(FIXED_INSTANT.plusMillis(ONE_HOUR_MS)));
        assertThat(claims.containsKey("email")).isFalse();
        assertThat(claims.containsKey("password")).isFalse();
        assertThat(claims.containsKey("passwordHash")).isFalse();
        assertThat(claims.containsKey("phoneNumber")).isFalse();
    }

    @Test
    void shouldRejectExpiredTokenUsingInjectableClock() {
        MutableClock clock = new MutableClock(FIXED_INSTANT);
        JwtService jwtService = createService(clock);
        String token = jwtService.generateToken("EMP-SAMPLE-002");

        clock.advanceSeconds(3601);

        assertThat(jwtService.isTokenValid(token)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void shouldRejectTamperedToken() {
        JwtService jwtService = createService(new MutableClock(FIXED_INSTANT));
        String token = jwtService.generateToken("EMP-SAMPLE-003");
        String[] parts = token.split("\\.");

        String signature = parts[2];
        char flipped = signature.charAt(0) == 'a' ? 'b' : 'a';
        String tamperedToken = parts[0] + "." + parts[1] + "." + flipped + signature.substring(1);

        assertThat(jwtService.isTokenValid(tamperedToken)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(tamperedToken))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void shouldRejectTokenSignedWithDifferentKey() {
        Clock clock = new MutableClock(FIXED_INSTANT);
        JwtService issuer = new JwtService(TEST_SECRET_BASE64, ONE_HOUR_MS, clock);
        JwtService verifier = new JwtService(OTHER_SECRET_BASE64, ONE_HOUR_MS, clock);

        String token = issuer.generateToken("EMP-SAMPLE-004");

        assertThat(verifier.isTokenValid(token)).isFalse();
        assertThatThrownBy(() -> verifier.parseAndValidateClaims(token))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void shouldRejectMalformedBlankAndNullTokens() {
        JwtService jwtService = createService(new MutableClock(FIXED_INSTANT));

        assertThat(jwtService.isTokenValid(null)).isFalse();
        assertThat(jwtService.isTokenValid("")).isFalse();
        assertThat(jwtService.isTokenValid("   ")).isFalse();
        assertThat(jwtService.isTokenValid("not.a.valid.jwt.token")).isFalse();

        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims("   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims("malformed-token"))
                .isInstanceOf(MalformedJwtException.class);
    }

    @Test
    void shouldRejectUnsignedAlgNoneToken() {
        JwtService jwtService = createService(new MutableClock(FIXED_INSTANT));

        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"EMP-SAMPLE-005\"}".getBytes(StandardCharsets.UTF_8));
        String unsignedToken = header + "." + payload + ".";

        assertThat(jwtService.isTokenValid(unsignedToken)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(unsignedToken))
                .isInstanceOf(UnsupportedJwtException.class);
    }

    @Test
    void shouldRejectHs384AndHs512TokensEvenWithSameKey() {
        JwtService jwtService = createService(new MutableClock(FIXED_INSTANT));
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET_BASE64));

        String hs384Token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("EMP-SAMPLE-006")
                .issuedAt(Date.from(FIXED_INSTANT))
                .expiration(Date.from(FIXED_INSTANT.plus(1, ChronoUnit.HOURS)))
                .signWith(key, Jwts.SIG.HS384)
                .compact();

        String hs512Token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("EMP-SAMPLE-007")
                .issuedAt(Date.from(FIXED_INSTANT))
                .expiration(Date.from(FIXED_INSTANT.plus(1, ChronoUnit.HOURS)))
                .signWith(key, Jwts.SIG.HS512)
                .compact();

        assertThat(jwtService.isTokenValid(hs384Token)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(hs384Token))
                .isInstanceOf(SignatureException.class);

        assertThat(jwtService.isTokenValid(hs512Token)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(hs512Token))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void shouldRejectTokenMissingSubjectOrExpiration() {
        JwtService jwtService = createService(new MutableClock(FIXED_INSTANT));
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET_BASE64));

        String missingSubjectToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(FIXED_INSTANT))
                .expiration(Date.from(FIXED_INSTANT.plus(1, ChronoUnit.HOURS)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        String missingExpirationToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject("EMP-SAMPLE-008")
                .issuedAt(Date.from(FIXED_INSTANT))
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThat(jwtService.isTokenValid(missingSubjectToken)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(missingSubjectToken))
                .isInstanceOf(MalformedJwtException.class);

        assertThat(jwtService.isTokenValid(missingExpirationToken)).isFalse();
        assertThatThrownBy(() -> jwtService.parseAndValidateClaims(missingExpirationToken))
                .isInstanceOf(MalformedJwtException.class);
    }

    @Test
    void shouldConvertConfiguredExpirationMillisecondsToSeconds() {
        JwtService jwtService = new JwtService(TEST_SECRET_BASE64, 3_600_000L, Clock.systemUTC());
        assertThat(jwtService.getExpirationSeconds()).isEqualTo(3600L);
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
