package eams.backend.auth.repository;

import eams.backend.auth.entity.RevokedToken;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class RevokedTokenRepositoryTest {

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    private static final String SAMPLE_HASH_1 =
            "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90";
    private static final String SAMPLE_HASH_2 =
            "0f9e8d7c6b5a4938271605f4e3d2c1b00f9e8d7c6b5a4938271605f4e3d2c1b0";

    @Test
    void shouldSaveRevokedTokenAndCheckExistence() {
        RevokedToken saved = revokedTokenRepository.saveAndFlush(
                RevokedToken.builder()
                        .tokenHash(SAMPLE_HASH_1)
                        .expiresAt(Instant.now().plus(1, ChronoUnit.HOURS))
                        .build()
        );

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getRevokedAt()).isNotNull();
        assertThat(revokedTokenRepository.existsByTokenHash(SAMPLE_HASH_1)).isTrue();
        assertThat(revokedTokenRepository.existsByTokenHash(SAMPLE_HASH_2)).isFalse();
    }

    @Test
    void shouldEnforceUniqueTokenHashConstraint() {
        revokedTokenRepository.saveAndFlush(
                RevokedToken.builder()
                        .tokenHash(SAMPLE_HASH_1)
                        .expiresAt(Instant.now().plus(1, ChronoUnit.HOURS))
                        .build()
        );

        RevokedToken duplicate = RevokedToken.builder()
                .tokenHash(SAMPLE_HASH_1)
                .expiresAt(Instant.now().plus(2, ChronoUnit.HOURS))
                .build();

        assertThatThrownBy(() -> revokedTokenRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldDeleteOnlyExpiredRevokedTokens() {
        Instant now = Instant.now();

        revokedTokenRepository.saveAndFlush(
                RevokedToken.builder()
                        .tokenHash(SAMPLE_HASH_1)
                        .expiresAt(now.minus(5, ChronoUnit.MINUTES))
                        .build()
        );
        revokedTokenRepository.saveAndFlush(
                RevokedToken.builder()
                        .tokenHash(SAMPLE_HASH_2)
                        .expiresAt(now.plus(30, ChronoUnit.MINUTES))
                        .build()
        );

        long deleted = revokedTokenRepository.deleteByExpiresAtBefore(now);

        assertThat(deleted).isEqualTo(1);
        assertThat(revokedTokenRepository.existsByTokenHash(SAMPLE_HASH_1)).isFalse();
        assertThat(revokedTokenRepository.existsByTokenHash(SAMPLE_HASH_2)).isTrue();
    }
}
