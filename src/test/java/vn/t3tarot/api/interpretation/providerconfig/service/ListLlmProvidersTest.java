package vn.t3tarot.api.interpretation.providerconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderConfig;
import vn.t3tarot.api.interpretation.providerconfig.repository.LlmProviderConfigHotPathRepository;

class ListLlmProvidersTest {

    private static final String KEY_SECRET = "sk-test-secret-value";

    private final MockEnvironment environment = new MockEnvironment();
    private final LlmProviderConfigHotPathRepository providers = mock(LlmProviderConfigHotPathRepository.class);
    private final ListLlmProviders useCase = new ListLlmProviders(providers, new ProviderKeyProbe(environment));

    private static LlmProviderConfig config(String code, boolean enabled, int priority) {
        return new LlmProviderConfig(
                code,
                enabled,
                "model-" + code,
                25000,
                4096,
                priority,
                "LLM_" + code.toUpperCase() + "_API_KEY",
                1,
                null,
                null,
                Instant.EPOCH);
    }

    @Test
    void returnsEveryProviderWithKeyPresenceAndNeverTheKeyValue() {
        environment.setProperty("LLM_OPENAI_API_KEY", KEY_SECRET);
        when(providers.findAll()).thenReturn(List.of(config("openai", false, 1), config("claude", false, 2)));

        List<LlmProviderResponse> result = useCase.execute(false);

        assertThat(result).extracting(LlmProviderResponse::code).containsExactly("openai", "claude");
        assertThat(result).extracting(LlmProviderResponse::keyPresent).containsExactly(true, false);
        assertThat(result.toString()).doesNotContain(KEY_SECRET);
        verify(providers, never()).findEnabled();
    }

    @Test
    void returnsOnlyTheEnabledProvidersWhenAsked() {
        when(providers.findEnabled()).thenReturn(List.of(config("claude", true, 2)));

        List<LlmProviderResponse> result = useCase.execute(true);

        assertThat(result).extracting(LlmProviderResponse::code).containsExactly("claude");
        verify(providers, never()).findAll();
    }

    @Test
    void returnsAnEmptyListWhenNothingIsEnabled() {
        when(providers.findEnabled()).thenReturn(List.of());

        assertThat(useCase.execute(true)).isEmpty();
    }
}
