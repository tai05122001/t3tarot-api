package vn.t3tarot.api.identity.session.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.security.jwt.AccessTokenRevocationProperties;
import vn.t3tarot.api.common.security.jwt.AccessTokenRevocationStore;
import vn.t3tarot.api.identity.IdentityTestProperties;
import vn.t3tarot.api.identity.shared.config.IdentityProperties;

class SessionFacadeRevocationTest {

    private static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(15);
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();

    private final Logout logout = mock(Logout.class);
    private final LogoutAll logoutAll = mock(LogoutAll.class);
    private final RevokeSession revokeSession = mock(RevokeSession.class);
    private final AccessTokenRevocationStore store = mock(AccessTokenRevocationStore.class);
    private final IdentityProperties identityProperties = IdentityTestProperties.identity();

    private SessionFacade facadeWith(AccessTokenRevocationStore revocationStore) {
        return new SessionFacade(
                mock(SessionIssuer.class),
                mock(RefreshSession.class),
                logout,
                logoutAll,
                mock(ListSessions.class),
                revokeSession,
                revocationStore,
                identityProperties);
    }

    @Test
    void usesTheAccessTokenLifetimeAsRevocationLifetime() {
        assertThat(identityProperties.accessTokenTtl()).isEqualTo(ACCESS_TOKEN_TTL);
    }

    @Test
    void logoutRevokesTheAccessTokensOfTheSessionsTheDatabaseRevoked() {
        List<UUID> revoked = List.of(SESSION_ID);
        when(logout.execute("refresh-token")).thenReturn(revoked);

        facadeWith(store).logout("refresh-token");

        verify(store).revoke(revoked, ACCESS_TOKEN_TTL);
    }

    @Test
    void logoutAllRevokesTheAccessTokensOfEverySessionTheDatabaseRevoked() {
        List<UUID> revoked = List.of(SESSION_ID, UUID.randomUUID(), UUID.randomUUID());
        when(logoutAll.execute(USER_ID)).thenReturn(revoked);

        facadeWith(store).logoutAll(USER_ID);

        verify(store).revoke(revoked, ACCESS_TOKEN_TTL);
    }

    @Test
    void revokeWritesDenylistOnlyWhenTheSessionWasRevokedNow() {
        when(revokeSession.execute(USER_ID, SESSION_ID)).thenReturn(true);

        facadeWith(store).revoke(USER_ID, SESSION_ID);

        verify(store).revoke(List.of(SESSION_ID), ACCESS_TOKEN_TTL);
    }

    @Test
    void revokeSkipsDenylistWhenTheSessionWasAlreadyRevoked() {
        when(revokeSession.execute(USER_ID, SESSION_ID)).thenReturn(false);

        facadeWith(store).revoke(USER_ID, SESSION_ID);

        verifyNoInteractions(store);
    }

    @Test
    void revokeSkipsDenylistWhenTheSessionDoesNotBelongToTheUser() {
        when(revokeSession.execute(USER_ID, SESSION_ID)).thenThrow(new ApiException(CommonErrorCode.NOT_FOUND));

        assertThatThrownBy(() -> facadeWith(store).revoke(USER_ID, SESSION_ID)).isInstanceOf(ApiException.class);

        verify(store, never()).revoke(any(), any());
    }

    @Test
    void logoutsStillSucceedWhenRedisIsUnavailable() {
        StringRedisTemplate failingTemplate = mock(StringRedisTemplate.class);
        when(failingTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("connection refused"));
        AccessTokenRevocationStore realStore = new AccessTokenRevocationStore(
                failingTemplate, new AccessTokenRevocationProperties(true), new SimpleMeterRegistry());
        when(logout.execute("refresh-token")).thenReturn(List.of(SESSION_ID));
        when(logoutAll.execute(USER_ID)).thenReturn(List.of(SESSION_ID));
        when(revokeSession.execute(USER_ID, SESSION_ID)).thenReturn(true);
        SessionFacade facade = facadeWith(realStore);

        assertThatCode(() -> {
                    facade.logout("refresh-token");
                    facade.logoutAll(USER_ID);
                    facade.revoke(USER_ID, SESSION_ID);
                })
                .doesNotThrowAnyException();
    }
}
