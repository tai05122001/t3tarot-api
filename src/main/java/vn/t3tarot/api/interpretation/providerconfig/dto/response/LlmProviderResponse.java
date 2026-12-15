package vn.t3tarot.api.interpretation.providerconfig.dto.response;

import java.time.Instant;
import java.util.UUID;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderConfig;

public record LlmProviderResponse(
        String code,
        boolean enabled,
        String model,
        int timeoutMs,
        int maxOutputTokens,
        int priority,
        String apiKeyEnv,
        boolean keyPresent,
        int revision,
        UUID updatedBy,
        Instant updatedAt) {

    public static LlmProviderResponse from(LlmProviderConfig config, boolean keyPresent) {
        return new LlmProviderResponse(
                config.code(),
                config.enabled(),
                config.model(),
                config.timeoutMs(),
                config.maxOutputTokens(),
                config.priority(),
                config.apiKeyEnv(),
                keyPresent,
                config.revision(),
                config.updatedBy(),
                config.updatedAt());
    }
}
