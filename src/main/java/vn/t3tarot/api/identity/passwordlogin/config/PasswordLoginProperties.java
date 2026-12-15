package vn.t3tarot.api.identity.passwordlogin.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import vn.t3tarot.api.common.security.ratelimit.RateLimitProperties;

@Validated
@ConfigurationProperties("t3tarot.identity.password-login")
public record PasswordLoginProperties(
        @DefaultValue @Valid RateLimit rateLimit,
        @DefaultValue @Valid Bulkhead bulkhead) {

    public record RateLimit(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("10") @Min(1) int maxAttemptsPerUsername,
            @NotNull @DefaultValue("60s") Duration usernameWindow,
            @DefaultValue("false") boolean ipEnabled,
            @DefaultValue("60") @Min(1) int maxAttemptsPerIp,
            @NotNull @DefaultValue("60s") Duration ipWindow) {

        public RateLimitProperties.Limit usernameLimit() {
            return new RateLimitProperties.Limit(maxAttemptsPerUsername, seconds(usernameWindow));
        }

        public RateLimitProperties.Limit ipLimit() {
            return new RateLimitProperties.Limit(maxAttemptsPerIp, seconds(ipWindow));
        }

        private static int seconds(Duration window) {
            return (int) Math.max(1, Math.min(window.toSeconds(), Integer.MAX_VALUE));
        }
    }

    public record Bulkhead(
            @DefaultValue("0") @Min(0) int maxConcurrent,
            @NotNull @DefaultValue("1s") Duration acquireTimeout) {

        public int permits() {
            return maxConcurrent > 0 ? maxConcurrent : Runtime.getRuntime().availableProcessors();
        }
    }
}
