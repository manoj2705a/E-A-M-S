package eams.backend.auth.security;

import eams.backend.auth.dto.LogoutResponse;
import eams.backend.auth.entity.RevokedToken;
import eams.backend.auth.repository.RevokedTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenRevocationServiceTest {

    private static final String SAMPLE_TOKEN = "eyJhbGciOiJIUzI1NiJ9.samplePayload.sampleSignature";
    private static final Instant FIXED_NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final Instant TOKEN_EXPIRY = FIXED_NOW.plus(1, ChronoUnit.HOURS);

    @Mock
    private RevokedTokenRepository revokedTokenRepository;

    @Mock
    private JwtService jwtService;

    private TokenRevocationService tokenRevocationService;

    @BeforeEach
    void setUp() {
        tokenRevocationService = new TokenRevocationService(
                revokedTokenRepository,
                jwtService,
                TransactionOperations.withoutTransaction(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    private Claims validClaims() {
        return Jwts.claims()
                .subject("EMP-LOGOUT-001")
                .expiration(Date.from(TOKEN_EXPIRY))
                .build();
    }

    @Test
    void shouldHashTokenWithSha256AndPersistHashAndExpirationWithoutRawToken() {
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(validClaims());
        when(revokedTokenRepository.existsByTokenHash(any())).thenReturn(false);

        tokenRevocationService.revokeToken(SAMPLE_TOKEN);

        ArgumentCaptor<RevokedToken> captor = ArgumentCaptor.forClass(RevokedToken.class);
        verify(revokedTokenRepository).saveAndFlush(captor.capture());

        RevokedToken saved = captor.getValue();
        assertThat(saved.getTokenHash()).hasSize(64);
        assertThat(saved.getTokenHash()).matches("^[0-9a-f]{64}$");
        assertThat(saved.getTokenHash()).isEqualTo(TokenRevocationService.hashToken(SAMPLE_TOKEN));
        assertThat(saved.getTokenHash()).doesNotContain(SAMPLE_TOKEN);
        assertThat(saved.getExpiresAt()).isEqualTo(TOKEN_EXPIRY);
    }

    @Test
    void shouldCheckRevokedVersusActiveTokensAndIgnoreBlankInputs() {
        String expectedHash = TokenRevocationService.hashToken(SAMPLE_TOKEN);
        when(revokedTokenRepository.existsByTokenHash(expectedHash)).thenReturn(true).thenReturn(false);

        assertThat(tokenRevocationService.isTokenRevoked(SAMPLE_TOKEN)).isTrue();
        assertThat(tokenRevocationService.isTokenRevoked("  " + SAMPLE_TOKEN + "  ")).isFalse();
        assertThat(tokenRevocationService.isTokenRevoked(null)).isFalse();
        assertThat(tokenRevocationService.isTokenRevoked("   ")).isFalse();
    }

    @Test
    void shouldSkipSaveWhenTokenIsAlreadyRevoked() {
        String expectedHash = TokenRevocationService.hashToken(SAMPLE_TOKEN);
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(validClaims());
        when(revokedTokenRepository.existsByTokenHash(expectedHash)).thenReturn(true);

        tokenRevocationService.revokeToken(SAMPLE_TOKEN);

        verify(revokedTokenRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldHandleConcurrentDuplicateRevocationRaceSafelyWhenHashExistsAfterCollision() {
        String expectedHash = TokenRevocationService.hashToken(SAMPLE_TOKEN);
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(validClaims());
        when(revokedTokenRepository.existsByTokenHash(expectedHash)).thenReturn(false).thenReturn(true);
        when(revokedTokenRepository.saveAndFlush(any(RevokedToken.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate uk_revoked_tokens_token_hash"));

        tokenRevocationService.revokeToken(SAMPLE_TOKEN);

        verify(revokedTokenRepository).saveAndFlush(any(RevokedToken.class));
    }

    @Test
    void shouldRethrowDataIntegrityViolationWhenConcurrentHashIsStillAbsent() {
        String expectedHash = TokenRevocationService.hashToken(SAMPLE_TOKEN);
        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN)).thenReturn(validClaims());
        when(revokedTokenRepository.existsByTokenHash(expectedHash)).thenReturn(false).thenReturn(false);
        when(revokedTokenRepository.saveAndFlush(any(RevokedToken.class)))
                .thenThrow(new DataIntegrityViolationException("Other constraint violation"));

        assertThatThrownBy(() -> tokenRevocationService.revokeToken(SAMPLE_TOKEN))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectNullBlankOrInvalidJwtBeforePersisting() {
        assertThatThrownBy(() -> tokenRevocationService.revokeToken(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tokenRevocationService.revokeToken("   "))
                .isInstanceOf(IllegalArgumentException.class);

        when(jwtService.parseAndValidateClaims(SAMPLE_TOKEN))
                .thenThrow(new ExpiredJwtException(null, null, "Expired"));

        assertThatThrownBy(() -> tokenRevocationService.revokeToken(SAMPLE_TOKEN))
                .isInstanceOf(ExpiredJwtException.class);

        verifyNoInteractions(revokedTokenRepository);
    }

    @Test
    void shouldPurgeExpiredTokensUsingConfiguredClockAndBuildLogoutResponse() {
        when(revokedTokenRepository.deleteByExpiresAtBefore(FIXED_NOW)).thenReturn(4L);

        long deleted = tokenRevocationService.purgeExpiredTokens();

        assertThat(deleted).isEqualTo(4L);
        verify(revokedTokenRepository).deleteByExpiresAtBefore(FIXED_NOW);

        LogoutResponse response = LogoutResponse.loggedOut();
        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("Logout successful");
    }
}
