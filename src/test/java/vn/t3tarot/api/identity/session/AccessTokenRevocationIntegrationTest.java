package vn.t3tarot.api.identity.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import vn.t3tarot.api.common.security.TestJwtFactory;
import vn.t3tarot.api.identity.IdentityIntegrationTest;

class AccessTokenRevocationIntegrationTest extends IdentityIntegrationTest {

    private static final String UNAUTHENTICATED = "error.auth.unauthenticated";

    @Autowired
    private StringRedisTemplate redisTemplate;

    private void expectAccepted(Tokens tokens) throws Exception {
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(tokens.accessToken())))
                .andExpect(status().isOk());
    }

    private void expectRejected(Tokens tokens) throws Exception {
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(tokens.accessToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(UNAUTHENTICATED));
    }

    private Tokens refreshed(Tokens tokens) throws Exception {
        String body = refreshWith(tokens.refreshToken())
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return new Tokens(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
    }

    private UUID sessionIdOf(Tokens tokens) {
        return scalar(
                UUID.class,
                "SELECT id FROM auth_session WHERE refresh_token_hash = ?",
                opaqueTokens.hash(tokens.refreshToken()));
    }

    private void logout(Tokens tokens) throws Exception {
        mockMvc.perform(postJson("/auth/logout", json("refreshToken", tokens.refreshToken())))
                .andExpect(status().isNoContent());
    }

    @Nested
    class WhenLoggingOut {

        @Test
        void rejectsTheOldAccessTokenAtOnce() throws Exception {
            Tokens tokens = registerVerifiedAndLogin();
            expectAccepted(tokens);

            logout(tokens);

            expectRejected(tokens);
        }

        @Test
        void rejectsEveryAccessTokenIssuedForTheSameSessionIncludingAfterRotation() throws Exception {
            Tokens first = registerVerifiedAndLogin();
            Tokens second = refreshed(first);
            expectAccepted(first);
            expectAccepted(second);

            logout(second);

            expectRejected(first);
            expectRejected(second);
        }

        @Test
        void keepsTheOtherSessionsOfTheSameUserWorking() throws Exception {
            Account account = registerVerifiedAccount();
            Tokens phone = loginTokens(account);
            Tokens laptop = loginTokens(account);

            logout(phone);

            expectRejected(phone);
            expectAccepted(laptop);
        }

        @Test
        void answersNoContentAndWritesNothingForAnUnknownRefreshToken() throws Exception {
            Tokens tokens = registerVerifiedAndLogin();

            mockMvc.perform(postJson("/auth/logout", json("refreshToken", "unknown-token-value")))
                    .andExpect(status().isNoContent());

            expectAccepted(tokens);
        }

        @Test
        void storesTheSessionIdInRedisWithTheAccessTokenLifetime() throws Exception {
            Tokens tokens = registerVerifiedAndLogin();
            UUID sessionId = sessionIdOf(tokens);

            logout(tokens);

            assertThat(redisTemplate.hasKey("rv:sid:" + sessionId)).isTrue();
            assertThat(redisTemplate.getExpire("rv:sid:" + sessionId))
                    .isBetween(1L, Duration.ofMinutes(15).toSeconds());
        }
    }

    @Nested
    class WhenLoggingOutEverywhere {

        @Test
        void rejectsTheAccessTokenOfEverySessionOfTheCaller() throws Exception {
            Account account = registerVerifiedAccount();
            Tokens phone = loginTokens(account);
            Tokens laptop = loginTokens(account);
            Tokens tablet = loginTokens(account);

            mockMvc.perform(post("/auth/logout-all").header("Authorization", bearer(phone.accessToken())))
                    .andExpect(status().isNoContent());

            expectRejected(phone);
            expectRejected(laptop);
            expectRejected(tablet);
        }

        @Test
        void leavesTheAccessTokensOfOtherUsersWorking() throws Exception {
            Tokens caller = registerVerifiedAndLogin();
            Tokens other = registerVerifiedAndLogin();

            mockMvc.perform(post("/auth/logout-all").header("Authorization", bearer(caller.accessToken())))
                    .andExpect(status().isNoContent());

            expectRejected(caller);
            expectAccepted(other);
        }
    }

    @Nested
    class WhenRevokingOneSession {

        @Test
        void rejectsOnlyTheAccessTokenOfTheRevokedSession() throws Exception {
            Account account = registerVerifiedAccount();
            Tokens phone = loginTokens(account);
            Tokens laptop = loginTokens(account);

            mockMvc.perform(delete("/auth/sessions/" + sessionIdOf(laptop))
                            .header("Authorization", bearer(phone.accessToken())))
                    .andExpect(status().isNoContent());

            expectRejected(laptop);
            expectAccepted(phone);
        }

        @Test
        void rejectsTheCallersOwnAccessTokenWhenItRevokesItsOwnSession() throws Exception {
            Tokens tokens = registerVerifiedAndLogin();

            mockMvc.perform(delete("/auth/sessions/" + sessionIdOf(tokens))
                            .header("Authorization", bearer(tokens.accessToken())))
                    .andExpect(status().isNoContent());

            expectRejected(tokens);
        }

        @Test
        void neverRevokesTheAccessTokenOfAnotherUsersSession() throws Exception {
            Tokens victim = registerVerifiedAndLogin();
            Tokens attacker = registerVerifiedAndLogin();
            UUID victimSession = sessionIdOf(victim);

            mockMvc.perform(delete("/auth/sessions/" + victimSession)
                            .header("Authorization", bearer(attacker.accessToken())))
                    .andExpect(status().isNotFound());

            expectAccepted(victim);
            assertThat(redisTemplate.hasKey("rv:sid:" + victimSession)).isFalse();
        }
    }

    @Nested
    class WhenTokenHasNoSessionId {

        @Test
        void stillAuthenticatesTokensThatPredateTheSessionClaim() throws Exception {
            Account account = registerVerifiedAccount();
            logout(loginTokens(account));
            String withoutSid = TestJwtFactory.trustedToken(
                    TestJwtFactory.validClaims().withSubject(userIdOf(account).toString()));

            mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(withoutSid)))
                    .andExpect(status().isOk());
        }
    }
}
