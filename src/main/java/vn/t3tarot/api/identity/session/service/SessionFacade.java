package vn.t3tarot.api.identity.session.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.security.jwt.AccessTokenRevocationStore;
import vn.t3tarot.api.identity.session.dto.response.SessionResponse;
import vn.t3tarot.api.identity.session.dto.response.TokenResponse;
import vn.t3tarot.api.identity.shared.config.IdentityProperties;
import vn.t3tarot.api.identity.shared.entity.ClientInfo;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionFacade {

    private final SessionIssuer sessionIssuer;
    private final RefreshSession refreshSession;
    private final Logout logout;
    private final LogoutAll logoutAll;
    private final ListSessions listSessions;
    private final RevokeSession revokeSession;
    private final AccessTokenRevocationStore accessTokenRevocationStore;
    private final IdentityProperties identityProperties;

    public TokenResponse start(UUID userId, UUID identityId, ClientInfo clientInfo, Instant now) {
        TokenResponse response = sessionIssuer.start(userId, identityId, clientInfo, now);
        log.info("session.start userId={}", userId);
        return response;
    }

    public TokenResponse refresh(String refreshToken) {
        TokenResponse response = refreshSession.execute(refreshToken);
        log.info("session.refresh");
        return response;
    }

    public void logout(String refreshToken) {
        List<UUID> revokedSessionIds = logout.execute(refreshToken);
        revokeAccessTokens(revokedSessionIds);
        log.info("session.logout");
    }

    public void logoutAll(UUID userId) {
        List<UUID> revokedSessionIds = logoutAll.execute(userId);
        revokeAccessTokens(revokedSessionIds);
        log.info("session.logoutAll userId={}", userId);
    }

    public List<SessionResponse> list(UUID userId, UUID currentSessionId) {
        return listSessions.execute(userId, currentSessionId);
    }

    public void revoke(UUID userId, UUID sessionId) {
        boolean isRevoked = revokeSession.execute(userId, sessionId);
        if (isRevoked) {
            revokeAccessTokens(List.of(sessionId));
        }
        log.info("session.revoke userId={} sessionId={}", userId, sessionId);
    }

    private void revokeAccessTokens(List<UUID> sessionIds) {
        accessTokenRevocationStore.revoke(sessionIds, identityProperties.accessTokenTtl());
    }
}
