package eams.backend.auth.security;

import eams.backend.auth.entity.RevokedToken;
import eams.backend.auth.repository.RevokedTokenRepository;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Server-side JWT revocation service backed by SHA-256 token digests in {@code revoked_tokens}.
 * Raw JWT strings are never persisted or logged.
 */
@Service
public class TokenRevocationService {

    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private final RevokedTokenRepository revokedTokenRepository;
    private final JwtService jwtService;
    private final TransactionOperations requiresNewTransaction;
    private final Clock clock;

    @Autowired
    public TokenRevocationService(
            RevokedTokenRepository revokedTokenRepository,
            JwtService jwtService,
            PlatformTransactionManager transactionManager) {
        this(
                revokedTokenRepository,
                jwtService,
                buildRequiresNewTransactionTemplate(transactionManager),
                Clock.systemUTC()
        );
    }

    TokenRevocationService(
            RevokedTokenRepository revokedTokenRepository,
            JwtService jwtService,
            TransactionOperations requiresNewTransaction,
            Clock clock) {
        this.revokedTokenRepository = Objects.requireNonNull(
                revokedTokenRepository, "RevokedTokenRepository must not be null.");
        this.jwtService = Objects.requireNonNull(jwtService, "JwtService must not be null.");
        this.requiresNewTransaction = Objects.requireNonNull(
                requiresNewTransaction, "TransactionOperations must not be null.");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
    }

    /**
     * Validates the JWT and stores its SHA-256 digest with expiration timestamp in an isolated
     * {@code REQUIRES_NEW} transaction so concurrent duplicate logouts remain safely idempotent.
     */
    public void revokeToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("JWT token must not be blank.");
        }

        String normalizedToken = rawToken.trim();
        Claims claims = jwtService.parseAndValidateClaims(normalizedToken);
        Instant expiresAt = claims.getExpiration().toInstant();
        String tokenHash = hashToken(normalizedToken);

        if (revokedTokenRepository.existsByTokenHash(tokenHash)) {
            return;
        }

        try {
            requiresNewTransaction.executeWithoutResult(status ->
                    revokedTokenRepository.saveAndFlush(RevokedToken.builder()
                            .tokenHash(tokenHash)
                            .expiresAt(expiresAt)
                            .build())
            );
        } catch (DataIntegrityViolationException ex) {
            if (!revokedTokenRepository.existsByTokenHash(tokenHash)) {
                throw ex;
            }
        }
    }

    /**
     * Checks whether the SHA-256 digest of the given JWT is recorded in the revocation denylist.
     */
    @Transactional(readOnly = true)
    public boolean isTokenRevoked(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        return revokedTokenRepository.existsByTokenHash(hashToken(rawToken.trim()));
    }

    /**
     * Periodically removes expired entries from {@code revoked_tokens}.
     */
    @Scheduled(
            fixedDelayString = "${app.jwt.revocation-cleanup-interval-ms:3600000}",
            initialDelayString = "${app.jwt.revocation-cleanup-initial-delay-ms:3600000}"
    )
    @Transactional
    public long purgeExpiredTokens() {
        return revokedTokenRepository.deleteByExpiresAtBefore(clock.instant());
    }

    static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(hashBytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable.", ex);
        }
    }

    private static TransactionTemplate buildRequiresNewTransactionTemplate(
            PlatformTransactionManager transactionManager) {
        Objects.requireNonNull(transactionManager, "PlatformTransactionManager must not be null.");
        DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return new TransactionTemplate(transactionManager, definition);
    }
}
