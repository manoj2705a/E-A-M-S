package eams.backend.auth.repository;

import eams.backend.auth.entity.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

/**
 * Spring Data JPA repository for server-side JWT revocation persistence.
 */
public interface RevokedTokenRepository extends JpaRepository<RevokedToken, Long> {

    boolean existsByTokenHash(String tokenHash);

    long deleteByExpiresAtBefore(Instant cutoff);
}
