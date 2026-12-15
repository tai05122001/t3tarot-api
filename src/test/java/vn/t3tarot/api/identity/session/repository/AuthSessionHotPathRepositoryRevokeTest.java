package vn.t3tarot.api.identity.session.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.identity.IdentityIntegrationTest;

class AuthSessionHotPathRepositoryRevokeTest extends IdentityIntegrationTest {

    @Autowired
    private AuthSessionHotPathRepository sessions;

    @Autowired
    private VietnamClock clock;

    private List<UUID> sessionIdsOf(Account account) {
        return jdbcClient.sql("SELECT id FROM auth_session WHERE user_id = :userId")
                .param("userId", userIdOf(account))
                .query(UUID.class)
                .list();
    }

    private boolean isRevoked(UUID sessionId) {
        return scalar(Boolean.class, "SELECT revoked_at IS NOT NULL FROM auth_session WHERE id = ?", sessionId);
    }

    @Test
    void revokeAllOfUserReturnsEveryNewlyRevokedSessionId() throws Exception {
        Account account = registerVerifiedAccount();
        loginTokens(account);
        loginTokens(account);
        List<UUID> expected = sessionIdsOf(account);

        List<UUID> revoked = sessions.revokeAllOfUser(userIdOf(account), clock.instant());

        assertThat(revoked).containsExactlyInAnyOrderElementsOf(expected).hasSize(2);
    }

    @Test
    void revokeAllOfUserSkipsSessionsAlreadyRevokedAndSessionsOfOtherUsers() throws Exception {
        Account account = registerVerifiedAccount();
        loginTokens(account);
        loginTokens(account);
        Account other = registerVerifiedAccount();
        loginTokens(other);
        UUID alreadyRevoked = sessionIdsOf(account).getFirst();
        execute("UPDATE auth_session SET revoked_at = now() WHERE id = ?", alreadyRevoked);

        List<UUID> revoked = sessions.revokeAllOfUser(userIdOf(account), clock.instant());

        assertThat(revoked).hasSize(1).doesNotContain(alreadyRevoked);
        assertThat(sessionIdsOf(other)).noneMatch(this::isRevoked);
    }

    @Test
    void revokeAllOfUserReturnsNothingWhenThereIsNothingToRevoke() throws Exception {
        Account account = registerVerifiedAccount();

        assertThat(sessions.revokeAllOfUser(userIdOf(account), clock.instant())).isEmpty();
    }

    @Test
    void revokeByHashReturnsTheIdOfTheSessionOfTheRefreshToken() throws Exception {
        Account account = registerVerifiedAccount();
        Tokens tokens = loginTokens(account);
        loginTokens(account);
        UUID expected = scalar(
                UUID.class, "SELECT id FROM auth_session WHERE refresh_token_hash = ?", opaqueTokens.hash(tokens.refreshToken()));

        List<UUID> revoked = sessions.revokeByHash(opaqueTokens.hash(tokens.refreshToken()), clock.instant());

        assertThat(revoked).containsExactly(expected);
        assertThat(isRevoked(expected)).isTrue();
    }

    @Test
    void revokeByHashMatchesThePreviousTokenOfARotatedSession() throws Exception {
        Tokens first = registerVerifiedAndLogin();
        mockMvc.perform(postJson("/auth/refresh", json("refreshToken", first.refreshToken())));

        List<UUID> revoked = sessions.revokeByHash(opaqueTokens.hash(first.refreshToken()), clock.instant());

        assertThat(revoked).hasSize(1);
    }

    @Test
    void revokeByHashReturnsNothingForUnknownOrAlreadyRevokedToken() throws Exception {
        Tokens tokens = registerVerifiedAndLogin();
        sessions.revokeByHash(opaqueTokens.hash(tokens.refreshToken()), clock.instant());

        assertThat(sessions.revokeByHash(opaqueTokens.hash(tokens.refreshToken()), clock.instant()))
                .isEmpty();
        assertThat(sessions.revokeByHash(opaqueTokens.hash("unknown-token-value"), clock.instant()))
                .isEmpty();
    }
}
