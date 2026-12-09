package vn.t3tarot.api.interpretation.providerconfig.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.t3tarot.api.interpretation.providerconfig.policy.ProviderConfigPolicy;

public record UpdateLlmProviderRequest(
        @NotNull Boolean enabled,
        @NotBlank
                @Size(max = ProviderConfigPolicy.MAX_MODEL_LENGTH)
                @Pattern(regexp = ProviderConfigPolicy.MODEL_REGEX)
                String model,
        @NotNull Integer timeoutMs,
        @NotNull Integer maxOutputTokens,
        @NotNull @Min(ProviderConfigPolicy.MIN_PRIORITY) @Max(ProviderConfigPolicy.MAX_PRIORITY) Integer priority,
        @NotBlank
                @Size(max = ProviderConfigPolicy.MAX_API_KEY_ENV_LENGTH)
                @Pattern(regexp = ProviderConfigPolicy.API_KEY_ENV_REGEX)
                String apiKeyEnv,
        @NotNull @Min(ProviderConfigPolicy.MIN_REVISION) Integer revision) {
}
