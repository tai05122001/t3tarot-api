package vn.t3tarot.api.interpretation.providerconfig.entity;

import java.time.Instant;
import java.util.UUID;

public record LlmProviderConfig(
        String code,
        boolean enabled,
        String model,
        int timeoutMs,
        int maxOutputTokens,
        int priority,
        String apiKeyEnv,
        int revision,
        UUID lastIdempotencyKey,
        UUID updatedBy,
        Instant updatedAt) {

    public boolean isResultOf(LlmProviderChange change) {
        return revision == change.expectedRevision() + 1
                && enabled == change.enabled()
                && model.equals(change.model())
                && timeoutMs == change.timeoutMs()
                && maxOutputTokens == change.maxOutputTokens()
                && priority == change.priority()
                && apiKeyEnv.equals(change.apiKeyEnv());
    }
}
