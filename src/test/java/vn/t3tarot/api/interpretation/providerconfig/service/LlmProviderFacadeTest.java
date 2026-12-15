package vn.t3tarot.api.interpretation.providerconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.interpretation.providerconfig.dto.request.UpdateLlmProviderRequest;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;
import vn.t3tarot.api.interpretation.shared.enumeration.InterpretationErrorCode;

class LlmProviderFacadeTest {

    private static final UUID ADMIN = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final IdempotencyKey KEY = new IdempotencyKey(UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10"));
    private static final UpdateLlmProviderRequest REQUEST =
            new UpdateLlmProviderRequest(true, "gpt-6-luna", 25000, 4096, 1, "LLM_OPENAI_API_KEY", 1);
    private static final LlmProviderResponse OPENAI = new LlmProviderResponse(
            "openai", true, "gpt-6-luna", 25000, 4096, 1, "LLM_OPENAI_API_KEY", true, 2, ADMIN, Instant.EPOCH);

    private final ListLlmProviders listLlmProviders = mock(ListLlmProviders.class);
    private final UpdateLlmProvider updateLlmProvider = mock(UpdateLlmProvider.class);
    private final LlmProviderFacade facade = new LlmProviderFacade(listLlmProviders, updateLlmProvider);

    @Test
    void listsEveryProvider() {
        when(listLlmProviders.execute(false)).thenReturn(List.of(OPENAI));

        assertThat(facade.list()).containsExactly(OPENAI);
    }

    @Test
    void listsOnlyEnabledProvidersInPriorityOrderForTheLlmClient() {
        when(listLlmProviders.execute(true)).thenReturn(List.of(OPENAI));

        assertThat(facade.listEnabledByPriority()).containsExactly(OPENAI);
    }

    @Test
    void returnsWhatTheUseCaseUpdated() {
        when(updateLlmProvider.execute(ADMIN, "openai", KEY, REQUEST)).thenReturn(OPENAI);

        assertThat(facade.update(ADMIN, "openai", KEY, REQUEST)).isSameAs(OPENAI);
    }

    @Test
    void letsBusinessErrorsReachTheCaller() {
        when(updateLlmProvider.execute(ADMIN, "codex", KEY, REQUEST))
                .thenThrow(new ApiException(InterpretationErrorCode.LLM_PROVIDER_NOT_FOUND));

        assertThatThrownBy(() -> facade.update(ADMIN, "codex", KEY, REQUEST)).isInstanceOf(ApiException.class);
    }
}
