package vn.t3tarot.api.identity.passwordlogin.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.security.ratelimit.RateLimitProperties;

class PasswordLoginPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static PasswordLoginProperties.RateLimit rateLimit(int maxPerUsername, Duration window) {
        return new PasswordLoginProperties.RateLimit(true, maxPerUsername, window, false, 60, Duration.ofSeconds(60));
    }

    private Set<String> violatedProperties(PasswordLoginProperties properties) {
        return validator.validate(properties).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    @Test
    void acceptsDefaultLikeConfiguration() {
        PasswordLoginProperties properties = new PasswordLoginProperties(
                rateLimit(10, Duration.ofSeconds(60)), new PasswordLoginProperties.Bulkhead(0, Duration.ofSeconds(1)));

        assertThat(validator.validate(properties)).isEmpty();
    }

    @Test
    void rejectsNonPositiveAttemptLimit() {
        PasswordLoginProperties properties = new PasswordLoginProperties(
                rateLimit(0, Duration.ofSeconds(60)), new PasswordLoginProperties.Bulkhead(0, Duration.ofSeconds(1)));

        assertThat(violatedProperties(properties)).containsExactly("rateLimit.maxAttemptsPerUsername");
    }

    @Test
    void rejectsNegativeBulkheadSize() {
        PasswordLoginProperties properties = new PasswordLoginProperties(
                rateLimit(10, Duration.ofSeconds(60)), new PasswordLoginProperties.Bulkhead(-1, Duration.ofSeconds(1)));

        assertThat(violatedProperties(properties)).containsExactly("bulkhead.maxConcurrent");
    }

    @Test
    void convertsWindowsToWholeSecondLimits() {
        PasswordLoginProperties.RateLimit rateLimit = new PasswordLoginProperties.RateLimit(
                true, 10, Duration.ofMinutes(2), true, 60, Duration.ofMillis(200));

        assertThat(rateLimit.usernameLimit()).isEqualTo(new RateLimitProperties.Limit(10, 120));
        assertThat(rateLimit.ipLimit()).isEqualTo(new RateLimitProperties.Limit(60, 1));
    }

    @Test
    void usesAvailableProcessorsWhenBulkheadSizeIsAuto() {
        assertThat(new PasswordLoginProperties.Bulkhead(0, Duration.ofSeconds(1)).permits())
                .isEqualTo(Runtime.getRuntime().availableProcessors());
        assertThat(new PasswordLoginProperties.Bulkhead(3, Duration.ofSeconds(1)).permits())
                .isEqualTo(3);
    }
}
