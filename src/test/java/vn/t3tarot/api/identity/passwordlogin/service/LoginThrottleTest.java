package vn.t3tarot.api.identity.passwordlogin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.security.SecureRandom;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.t3tarot.api.common.error.RateLimitedException;
import vn.t3tarot.api.common.security.ratelimit.RateLimitCounter;
import vn.t3tarot.api.common.security.ratelimit.RateLimitDecision;
import vn.t3tarot.api.common.security.ratelimit.RateLimitProperties;
import vn.t3tarot.api.identity.passwordlogin.config.PasswordLoginProperties;
import vn.t3tarot.api.identity.shared.service.OpaqueTokens;

class LoginThrottleTest {

    private static final String USERNAME_PREFIX = "rl:login:user:";
    private static final String IP_PREFIX = "rl:login:ip:";

    private final RateLimitCounter counter = mock(RateLimitCounter.class);
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final OpaqueTokens opaqueTokens = new OpaqueTokens(new SecureRandom());

    private LoginThrottle throttle(boolean enabled, boolean ipEnabled) {
        PasswordLoginProperties properties = new PasswordLoginProperties(
                new PasswordLoginProperties.RateLimit(
                        enabled, 10, Duration.ofSeconds(60), ipEnabled, 60, Duration.ofSeconds(30)),
                new PasswordLoginProperties.Bulkhead(2, Duration.ofSeconds(1)));
        return new LoginThrottle(counter, properties, opaqueTokens, meterRegistry);
    }

    private double rejected(String reason) {
        return meterRegistry.get("login_rejected_total").tag("reason", reason).counter().count();
    }

    @Test
    void allowsWhenUsernameIsUnderLimit() {
        when(counter.consume(startsWith(USERNAME_PREFIX), any())).thenReturn(RateLimitDecision.allowed());

        assertThatCode(() -> throttle(true, false).check("Alice", "10.0.0.1")).doesNotThrowAnyException();
    }

    @Test
    void rejectsWithRetryAfterWhenUsernameIsOverLimit() {
        when(counter.consume(startsWith(USERNAME_PREFIX), any())).thenReturn(RateLimitDecision.rejected(37));

        assertThatThrownBy(() -> throttle(true, false).check("alice", "10.0.0.1"))
                .isInstanceOfSatisfying(RateLimitedException.class, ex -> assertThat(ex.getRetryAfterSeconds())
                        .isEqualTo(37));
        assertThat(rejected("rate_limit_username")).isEqualTo(1.0);
    }

    @Test
    void usesTheConfiguredUsernameLimit() {
        when(counter.consume(any(), any())).thenReturn(RateLimitDecision.allowed());
        ArgumentCaptor<RateLimitProperties.Limit> limit = ArgumentCaptor.forClass(RateLimitProperties.Limit.class);

        throttle(true, false).check("alice", "10.0.0.1");

        verify(counter).consume(any(), limit.capture());
        assertThat(limit.getValue()).isEqualTo(new RateLimitProperties.Limit(10, 60));
    }

    @Test
    void keysByHashOfNormalizedUsernameAndNeverByRawName() {
        when(counter.consume(any(), any())).thenReturn(RateLimitDecision.allowed());
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        LoginThrottle throttle = throttle(true, false);

        throttle.check("  Alice ", "10.0.0.1");
        throttle.check("alice", "10.0.0.2");

        verify(counter, times(2)).consume(key.capture(), any());
        assertThat(key.getAllValues().get(0)).isEqualTo(key.getAllValues().get(1));
        assertThat(key.getValue()).startsWith(USERNAME_PREFIX).doesNotContain("alice").hasSize(USERNAME_PREFIX.length() + 64);
    }

    @Test
    void doesNotCheckIpWhenIpLimitIsDisabled() {
        when(counter.consume(startsWith(USERNAME_PREFIX), any())).thenReturn(RateLimitDecision.allowed());

        throttle(true, false).check("alice", "10.0.0.1");

        verify(counter, never()).consume(startsWith(IP_PREFIX), any());
    }

    @Test
    void rejectsByIpBeforeCountingTheUsername() {
        when(counter.consume(startsWith(IP_PREFIX), any())).thenReturn(RateLimitDecision.rejected(12));

        assertThatThrownBy(() -> throttle(true, true).check("alice", "10.0.0.1"))
                .isInstanceOfSatisfying(RateLimitedException.class, ex -> assertThat(ex.getRetryAfterSeconds())
                        .isEqualTo(12));

        verify(counter, never()).consume(startsWith(USERNAME_PREFIX), any());
        assertThat(rejected("rate_limit_ip")).isEqualTo(1.0);
    }

    @Test
    void usesTheConfiguredIpLimit() {
        when(counter.consume(any(), any())).thenReturn(RateLimitDecision.allowed());
        ArgumentCaptor<RateLimitProperties.Limit> limit = ArgumentCaptor.forClass(RateLimitProperties.Limit.class);

        throttle(true, true).check("alice", "10.0.0.1");

        verify(counter).consume(eq(IP_PREFIX + "10.0.0.1"), limit.capture());
        assertThat(limit.getValue()).isEqualTo(new RateLimitProperties.Limit(60, 30));
    }

    @Test
    void skipsIpCheckWhenAddressIsUnknown() {
        when(counter.consume(startsWith(USERNAME_PREFIX), any())).thenReturn(RateLimitDecision.allowed());

        throttle(true, true).check("alice", null);

        verify(counter, never()).consume(startsWith(IP_PREFIX), any());
    }

    @Test
    void doesNothingWhenDisabled() {
        throttle(false, true).check("alice", "10.0.0.1");

        verifyNoInteractions(counter);
    }
}
