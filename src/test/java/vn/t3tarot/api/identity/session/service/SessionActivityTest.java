package vn.t3tarot.api.identity.session.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.identity.GoogleTokenFactory;
import vn.t3tarot.api.identity.IdentityIntegrationTest;

class SessionActivityTest extends IdentityIntegrationTest {

    @Autowired
    private VietnamClock vietnamClock;

    private long activityRowsOf(UUID userId) {
        return scalar(Long.class, "SELECT count(*) FROM user_daily_activity WHERE user_id = ?", userId);
    }

    private boolean hasActivityOn(UUID userId, LocalDate date) {
        return scalar(
                Boolean.class,
                "SELECT EXISTS (SELECT 1 FROM user_daily_activity WHERE user_id = ? AND activity_date = ?)",
                userId,
                date);
    }

    @Test
    void recordsTodayInVietnamAfterAPasswordLogin() throws Exception {
        Account account = registerVerifiedAccount();
        UUID userId = userIdOf(account);
        assertThat(activityRowsOf(userId)).isZero();

        loginAs(account).andExpect(status().isOk());

        assertThat(hasActivityOn(userId, vietnamClock.today())).isTrue();
        assertThat(activityRowsOf(userId)).isEqualTo(1);
    }

    @Test
    void keepsOneRowPerDayWhenLoggingInAgain() throws Exception {
        Account account = registerVerifiedAccount();
        UUID userId = userIdOf(account);

        loginAs(account).andExpect(status().isOk());
        loginAs(account).andExpect(status().isOk());

        assertThat(activityRowsOf(userId)).isEqualTo(1);
    }

    @Test
    void recordsNothingWhenThePasswordIsWrong() throws Exception {
        Account account = registerVerifiedAccount();
        UUID userId = userIdOf(account);

        mockMvc.perform(postJson("/auth/login", json("username", account.username(), "password", "wrong-password-1")))
                .andExpect(status().isUnauthorized());

        assertThat(activityRowsOf(userId)).isZero();
    }

    @Test
    void recordsTodayAfterARefresh() throws Exception {
        Account account = registerVerifiedAccount();
        UUID userId = userIdOf(account);
        Tokens tokens = loginTokens(account);
        execute("DELETE FROM user_daily_activity WHERE user_id = ?", userId);

        refreshWith(tokens.refreshToken()).andExpect(status().isOk());

        assertThat(hasActivityOn(userId, vietnamClock.today())).isTrue();
    }

    @Test
    void recordsNothingWhenTheRefreshTokenIsRejected() throws Exception {
        Account account = registerVerifiedAccount();
        UUID userId = userIdOf(account);
        loginTokens(account);
        execute("DELETE FROM user_daily_activity WHERE user_id = ?", userId);

        refreshWith("unknown-refresh-token-value").andExpect(status().isUnauthorized());

        assertThat(activityRowsOf(userId)).isZero();
    }

    @Test
    void recordsTodayAfterAGoogleLogin() throws Exception {
        String subject = "google-" + UUID.randomUUID();
        String email = "google-" + UUID.randomUUID() + "@example.test";

        mockMvc.perform(postJson("/auth/social/google", json("idToken", GoogleTokenFactory.validToken(subject, email))))
                .andExpect(status().isOk());

        UUID userId = scalar(UUID.class, "SELECT user_id FROM user_identity WHERE provider_subject = ?", subject);
        assertThat(hasActivityOn(userId, vietnamClock.today())).isTrue();
    }
}
