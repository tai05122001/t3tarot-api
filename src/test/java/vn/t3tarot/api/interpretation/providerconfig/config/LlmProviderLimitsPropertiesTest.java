package vn.t3tarot.api.interpretation.providerconfig.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LlmProviderLimitsPropertiesTest {

    private final LlmProviderLimitsProperties limits = new LlmProviderLimitsProperties(1000, 120000, 256, 32768);

    @ParameterizedTest
    @CsvSource({"999, false", "1000, true", "25000, true", "120000, true", "120001, false", "0, false", "-1, false"})
    void checksTheTimeoutAgainstTheInclusiveRange(int timeoutMs, boolean expected) {
        assertThat(limits.isTimeoutAllowed(timeoutMs)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"255, false", "256, true", "4096, true", "32768, true", "32769, false", "0, false"})
    void checksMaxOutputTokensAgainstTheInclusiveRange(int maxOutputTokens, boolean expected) {
        assertThat(limits.isMaxOutputTokensAllowed(maxOutputTokens)).isEqualTo(expected);
    }

    @Test
    void rejectsATimeoutRangeWhoseMinimumExceedsItsMaximum() {
        assertThatThrownBy(() -> new LlmProviderLimitsProperties(5000, 1000, 256, 32768))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAMaxOutputRangeWhoseMinimumExceedsItsMaximum() {
        assertThatThrownBy(() -> new LlmProviderLimitsProperties(1000, 120000, 4096, 256))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
