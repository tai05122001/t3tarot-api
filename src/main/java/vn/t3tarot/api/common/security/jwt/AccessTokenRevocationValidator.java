package vn.t3tarot.api.common.security.jwt;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.constant.AccessTokenClaims;

@Component
@RequiredArgsConstructor
public class AccessTokenRevocationValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error REVOKED =
            new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Access token session has been revoked", null);

    private final AccessTokenRevocationStore store;

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Optional<UUID> sessionId = sessionIdOf(jwt);
        if (sessionId.isPresent() && store.isRevoked(sessionId.get())) {
            return OAuth2TokenValidatorResult.failure(REVOKED);
        }
        return OAuth2TokenValidatorResult.success();
    }

    private static Optional<UUID> sessionIdOf(Jwt jwt) {
        if (!(jwt.getClaims().get(AccessTokenClaims.SESSION_ID) instanceof String raw)) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(raw));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
