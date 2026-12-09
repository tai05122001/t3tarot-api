package vn.t3tarot.api.interpretation.providerconfig.entity;

public record LlmProviderChange(
        boolean enabled,
        String model,
        int timeoutMs,
        int maxOutputTokens,
        int priority,
        String apiKeyEnv,
        int expectedRevision) {
}
