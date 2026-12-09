package vn.t3tarot.api.interpretation.providerconfig.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("t3tarot.interpretation.llm-provider-limits")
public record LlmProviderLimitsProperties(
        @DefaultValue("1000") @Min(1) int timeoutMinMs,
        @DefaultValue("120000") @Min(1) int timeoutMaxMs,
        @DefaultValue("256") @Min(1) int maxOutputTokensMin,
        @DefaultValue("32768") @Min(1) int maxOutputTokensMax) {

    public LlmProviderLimitsProperties {
        if (timeoutMinMs > timeoutMaxMs) {
            throw new IllegalArgumentException("timeout-min-ms must not exceed timeout-max-ms");
        }
        if (maxOutputTokensMin > maxOutputTokensMax) {
            throw new IllegalArgumentException("max-output-tokens-min must not exceed max-output-tokens-max");
        }
    }

    public boolean isTimeoutAllowed(int timeoutMs) {
        return timeoutMs >= timeoutMinMs && timeoutMs <= timeoutMaxMs;
    }

    public boolean isMaxOutputTokensAllowed(int maxOutputTokens) {
        return maxOutputTokens >= maxOutputTokensMin && maxOutputTokens <= maxOutputTokensMax;
    }
}
