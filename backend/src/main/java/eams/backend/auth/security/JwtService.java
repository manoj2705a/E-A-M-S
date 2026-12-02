package eams.backend.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SecureDigestAlgorithm;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;

/**
 * Service responsible for HS256 JWT issuance, signature/algorithm validation, and claim extraction.
 * Secrets and raw JWT strings are never logged or included in exception messages.
 */
@Service
public class JwtService {

    private static final int MIN_HS256_KEY_BYTES = 32;
    private static final long MIN_EXPIRATION_MS = 1000L;

    private final SecretKey signingKey;
    private final JwtParser jwtParser;
    private final long expirationMs;
    private final Clock clock;

    @Autowired
    public JwtService(
            @Value("${app.jwt.secret}") String base64Secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs) {
        this(base64Secret, expirationMs, Clock.systemUTC());
    }

    JwtService(String base64Secret, long expirationMs, Clock clock) {
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
        if (expirationMs < MIN_EXPIRATION_MS) {
            throw new IllegalStateException("JWT expiration must be at least 1000 milliseconds.");
        }
        this.expirationMs = expirationMs;
        this.signingKey = buildSigningKey(base64Secret);
        var parserBuilder = Jwts.parser()
                .verifyWith(this.signingKey)
                .clock(() -> Date.from(this.clock.instant()));
        var sigBuilder = parserBuilder.sig();
        for (SecureDigestAlgorithm<?, ?> algorithm : Jwts.SIG.get().values()) {
            if (!Jwts.SIG.HS256.equals(algorithm)) {
                sigBuilder.remove(algorithm);
            }
        }
        this.jwtParser = sigBuilder.and().build();
    }

    /**
     * Generates a signed HS256 JWT containing only standard non-PII registered claims.
     */
    public String generateToken(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID must not be blank.");
        }

        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plusMillis(expirationMs);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(employeeId.trim())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Parses and validates a JWT's structure, HS256 algorithm, signature, expiration, and required claims.
     */
    public Claims parseAndValidateClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("JWT token must not be blank.");
        }

        Jws<Claims> parsed = jwtParser.parseSignedClaims(token);
        String algorithm = parsed.getHeader().getAlgorithm();
        if (!Jwts.SIG.HS256.getId().equals(algorithm)) {
            throw new UnsupportedJwtException("Unsupported JWT signing algorithm.");
        }

        Claims claims = parsed.getPayload();
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank() || claims.getExpiration() == null) {
            throw new MalformedJwtException("JWT token is missing required claims.");
        }
        return claims;
    }

    /**
     * Extracts the authenticated employee identifier from a validated JWT.
     */
    public String extractEmployeeId(String token) {
        return parseAndValidateClaims(token).getSubject();
    }

    /**
     * Extracts the expiration timestamp from a validated JWT.
     */
    public Instant extractExpiration(String token) {
        return parseAndValidateClaims(token).getExpiration().toInstant();
    }

    /**
     * Safely checks whether a JWT is structurally valid, HS256-signed, unexpired, and well-formed.
     */
    public boolean isTokenValid(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            parseAndValidateClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * Returns the configured JWT lifetime in whole seconds.
     */
    public long getExpirationSeconds() {
        return expirationMs / 1000L;
    }

    private static SecretKey buildSigningKey(String base64Secret) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("JWT secret must not be blank.");
        }

        final byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(base64Secret.trim());
        } catch (DecodingException | IllegalArgumentException ex) {
            throw new IllegalStateException("JWT secret must be a valid Base64-encoded value.");
        }

        if (keyBytes.length < MIN_HS256_KEY_BYTES) {
            throw new IllegalStateException("JWT secret must be at least 256 bits (32 bytes) for HS256.");
        }

        return Keys.hmacShaKeyFor(keyBytes);
    }
}
