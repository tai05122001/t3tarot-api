package vn.t3tarot.api.identity.passwordlogin.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.HexFormat;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.error.RateLimitedException;
import vn.t3tarot.api.common.security.ratelimit.RateLimitCounter;
import vn.t3tarot.api.common.security.ratelimit.RateLimitDecision;
import vn.t3tarot.api.identity.passwordlogin.config.PasswordLoginProperties;
import vn.t3tarot.api.identity.shared.service.IdentityNormalizer;
import vn.t3tarot.api.identity.shared.service.OpaqueTokens;

@Component
class LoginThrottle {

    private static final String USERNAME_KEY_PREFIX = "rl:login:user:";
    private static final String IP_KEY_PREFIX = "rl:login:ip:";
    private static final String REJECTED_METRIC = "login_rejected_total";

    private final RateLimitCounter counter;
    private final PasswordLoginProperties.RateLimit properties;
    private final OpaqueTokens opaqueTokens;
    private final Counter rejectedByIp;
    private final Counter rejectedByUsername;

    LoginThrottle(
            RateLimitCounter counter,
            PasswordLoginProperties properties,
            OpaqueTokens opaqueTokens,
            MeterRegistry meterRegistry) {
        this.counter = counter;
        this.properties = properties.rateLimit();
        this.opaqueTokens = opaqueTokens;
        this.rejectedByIp = rejectedCounter(meterRegistry, "rate_limit_ip");
        this.rejectedByUsername = rejectedCounter(meterRegistry, "rate_limit_username");
    }

    void check(String username, String ipAddress) {
        if (!properties.enabled()) {
            return;
        }
        if (properties.ipEnabled() && ipAddress != null) {
            rejectIfBlocked(counter.consume(IP_KEY_PREFIX + ipAddress, properties.ipLimit()), rejectedByIp);
        }
        rejectIfBlocked(
                counter.consume(USERNAME_KEY_PREFIX + usernameKey(username), properties.usernameLimit()),
                rejectedByUsername);
    }

    private String usernameKey(String username) {
        return HexFormat.of().formatHex(opaqueTokens.hash(IdentityNormalizer.username(username)));
    }

    private static void rejectIfBlocked(RateLimitDecision decision, Counter rejected) {
        if (!decision.isAllowed()) {
            rejected.increment();
            throw new RateLimitedException(decision.retryAfterSeconds());
        }
    }

    private static Counter rejectedCounter(MeterRegistry meterRegistry, String reason) {
        return Counter.builder(REJECTED_METRIC)
                .description("Password login attempts rejected before verifying the password")
                .tag("reason", reason)
                .register(meterRegistry);
    }
}
