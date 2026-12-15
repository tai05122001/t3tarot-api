package vn.t3tarot.api.common.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import vn.t3tarot.api.common.constant.AccessTokenClaims;

class AccessTokenRevocationValidatorTest {

    private final AccessTokenRevocationStore store = mock(AccessTokenRevocationStore.class);
    private final AccessTokenRevocationValidator validator = new AccessTokenRevocationValidator(store);

    private static Jwt jwtWith(String claimName, Object claimValue) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim(claimName, claimValue)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .build();
    }

    private static Jwt jwtWithoutSessionId() {
        return jwtWith(AccessTokenClaims.ROLES, List.of("USER"));
    }

    @Test
    void rejectsTokenWhoseSessionIsRevoked() {
        UUID sessionId = UUID.randomUUID();
        when(store.isRevoked(sessionId)).thenReturn(true);

        OAuth2TokenValidatorResult result = validator.validate(jwtWith(AccessTokenClaims.SESSION_ID, sessionId.toString()));

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).singleElement().satisfies(error -> assertThat(error.getErrorCode())
                .isEqualTo(OAuth2ErrorCodes.INVALID_TOKEN));
    }

    @Test
    void acceptsTokenWhoseSessionIsNotRevoked() {
        UUID sessionId = UUID.randomUUID();
        when(store.isRevoked(sessionId)).thenReturn(false);

        OAuth2TokenValidatorResult result = validator.validate(jwtWith(AccessTokenClaims.SESSION_ID, sessionId.toString()));

        assertThat(result.hasErrors()).isFalse();
        verify(store).isRevoked(sessionId);
    }

    @Test
    void acceptsTokenWithoutSessionIdWithoutAskingTheStore() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWithoutSessionId());

        assertThat(result.hasErrors()).isFalse();
        verifyNoInteractions(store);
    }

    @Test
    void acceptsTokenWhoseSessionIdIsNotAUuidWithoutAskingTheStore() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWith(AccessTokenClaims.SESSION_ID, "not-a-uuid"));

        assertThat(result.hasErrors()).isFalse();
        verifyNoInteractions(store);
    }

    @Test
    void acceptsTokenWhoseSessionIdIsNotAStringWithoutAskingTheStore() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWith(AccessTokenClaims.SESSION_ID, 42L));

        assertThat(result.hasErrors()).isFalse();
        verifyNoInteractions(store);
    }
}
