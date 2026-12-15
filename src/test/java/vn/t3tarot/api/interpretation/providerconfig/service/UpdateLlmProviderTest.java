package vn.t3tarot.api.interpretation.providerconfig.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.constant.ErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.interpretation.providerconfig.config.LlmProviderLimitsProperties;
import vn.t3tarot.api.interpretation.providerconfig.dto.request.UpdateLlmProviderRequest;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderChange;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderConfig;
import vn.t3tarot.api.interpretation.providerconfig.repository.LlmProviderConfigHotPathRepository;
import vn.t3tarot.api.interpretation.shared.enumeration.InterpretationErrorCode;

class UpdateLlmProviderTest {

    private static final UUID ADMIN = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final UUID KEY_VALUE = UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10");
    private static final IdempotencyKey KEY = new IdempotencyKey(KEY_VALUE);
    private static final Instant NOW = Instant.parse("2026-12-02T05:00:00Z");
    private static final String OPENAI_ENV = "LLM_OPENAI_API_KEY";
    private static final String KEY_SECRET = "sk-test-secret-value";

    private final MockEnvironment environment = new MockEnvironment();
    private final LlmProviderConfigHotPathRepository providers = mock(LlmProviderConfigHotPathRepository.class);
    private final AuditApi auditApi = mock(AuditApi.class);
    private final UpdateLlmProvider useCase = new UpdateLlmProvider(
            new VietnamClock(Clock.fixed(NOW, ZoneOffset.UTC)),
            new LlmProviderLimitsProperties(1000, 120000, 256, 32768),
            providers,
            new ProviderKeyProbe(environment),
            auditApi);

    private static LlmProviderConfig config(boolean enabled, int revision, UUID lastKey) {
        return new LlmProviderConfig(
                "openai", enabled, "gpt-6-luna", 25000, 4096, 1, OPENAI_ENV, revision, lastKey, null, NOW);
    }

    private static UpdateLlmProviderRequest request(
            boolean enabled, int timeoutMs, int maxOutputTokens, int revision) {
        return new UpdateLlmProviderRequest(
                enabled, "gpt-6-luna", timeoutMs, maxOutputTokens, 1, OPENAI_ENV, revision);
    }

    private static UpdateLlmProviderRequest enableRequest(int revision) {
        return request(true, 25000, 4096, revision);
    }

    private static LlmProviderChange changeOf(UpdateLlmProviderRequest request) {
        return new LlmProviderChange(
                request.enabled(),
                request.model(),
                request.timeoutMs(),
                request.maxOutputTokens(),
                request.priority(),
                request.apiKeyEnv(),
                request.revision());
    }

    private static ErrorCode errorOf(Throwable thrown) {
        return ((ApiException) thrown).getErrorCode();
    }

    @Nested
    class WhenRevisionMatches {

        @Test
        void updatesAndAuditsOnlyTheChangedFieldsWithoutAnyKeyValue() {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            UpdateLlmProviderRequest request = enableRequest(1);
            LlmProviderConfig after = config(true, 2, KEY_VALUE);
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));
            when(providers.updateIfRevisionMatches("openai", changeOf(request), KEY_VALUE, ADMIN, NOW))
                    .thenReturn(Optional.of(after));

            LlmProviderResponse response = useCase.execute(ADMIN, "openai", KEY, request);

            assertThat(response.enabled()).isTrue();
            assertThat(response.revision()).isEqualTo(2);
            assertThat(response.keyPresent()).isTrue();
            ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
            verify(auditApi).record(audit.capture());
            assertThat(audit.getValue().actorType()).isEqualTo(AuditActorType.STAFF);
            assertThat(audit.getValue().actorId()).isEqualTo(ADMIN.toString());
            assertThat(audit.getValue().action()).isEqualTo("LLM_PROVIDER_UPDATED");
            assertThat(audit.getValue().entityType()).isEqualTo("LLM_PROVIDER");
            assertThat(audit.getValue().entityId()).isEqualTo("openai");
            assertThat(audit.getValue().details())
                    .isEqualTo(Map.of("enabled", "false->true", "revision", "2"));
            assertThat(audit.getValue().details().toString()).doesNotContain(KEY_SECRET);
        }

        @Test
        void auditsEveryFieldThatChanged() {
            environment.setProperty("LLM_OPENAI_ALT_API_KEY", KEY_SECRET);
            UpdateLlmProviderRequest request =
                    new UpdateLlmProviderRequest(true, "gpt-6-mini", 30000, 2048, 5, "LLM_OPENAI_ALT_API_KEY", 1);
            LlmProviderConfig after = new LlmProviderConfig(
                    "openai", true, "gpt-6-mini", 30000, 2048, 5, "LLM_OPENAI_ALT_API_KEY", 2, KEY_VALUE, ADMIN, NOW);
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));
            when(providers.updateIfRevisionMatches("openai", changeOf(request), KEY_VALUE, ADMIN, NOW))
                    .thenReturn(Optional.of(after));

            useCase.execute(ADMIN, "openai", KEY, request);

            ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
            verify(auditApi).record(audit.capture());
            assertThat(audit.getValue().details())
                    .containsEntry("enabled", "false->true")
                    .containsEntry("model", "gpt-6-luna->gpt-6-mini")
                    .containsEntry("timeoutMs", "25000->30000")
                    .containsEntry("maxOutputTokens", "4096->2048")
                    .containsEntry("priority", "1->5")
                    .containsEntry("apiKeyEnv", "LLM_OPENAI_API_KEY->LLM_OPENAI_ALT_API_KEY")
                    .containsEntry("revision", "2");
        }

        @Test
        void disablesWithoutRequiringTheKeyVariable() {
            UpdateLlmProviderRequest request = request(false, 25000, 4096, 3);
            when(providers.find("openai")).thenReturn(Optional.of(config(true, 3, null)));
            when(providers.updateIfRevisionMatches("openai", changeOf(request), KEY_VALUE, ADMIN, NOW))
                    .thenReturn(Optional.of(config(false, 4, KEY_VALUE)));

            LlmProviderResponse response = useCase.execute(ADMIN, "openai", KEY, request);

            assertThat(response.enabled()).isFalse();
            assertThat(response.keyPresent()).isFalse();
        }
    }

    @Nested
    class WhenRejected {

        @Test
        void failsWithNotFoundWhenTheProviderDoesNotExist() {
            when(providers.find("codex")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> useCase.execute(ADMIN, "codex", KEY, enableRequest(1)))
                    .satisfies(thrown ->
                            assertThat(errorOf(thrown)).isEqualTo(InterpretationErrorCode.LLM_PROVIDER_NOT_FOUND));
            verifyNoInteractions(auditApi);
        }

        @Test
        void failsWithRevisionConflictWhenRevisionIsStale() {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 3, null)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, enableRequest(1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown))
                            .isEqualTo(InterpretationErrorCode.LLM_PROVIDER_REVISION_CONFLICT));
            verify(providers, never()).updateIfRevisionMatches(any(), any(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void failsWhenEnablingWithoutTheKeyVariable() {
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, enableRequest(1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown))
                            .isEqualTo(InterpretationErrorCode.LLM_PROVIDER_KEY_NOT_PRESENT));
            verify(providers, never()).updateIfRevisionMatches(any(), any(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void treatsABlankKeyVariableAsMissing() {
            environment.setProperty(OPENAI_ENV, "  ");
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, enableRequest(1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown))
                            .isEqualTo(InterpretationErrorCode.LLM_PROVIDER_KEY_NOT_PRESENT));
        }

        @ParameterizedTest
        @ValueSource(ints = {999, 120001, 0, -5})
        void failsWhenTimeoutIsOutsideTheConfiguredRange(int timeoutMs) {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, request(true, timeoutMs, 4096, 1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown))
                            .isEqualTo(InterpretationErrorCode.LLM_PROVIDER_TIMEOUT_OUT_OF_RANGE));
            verifyNoInteractions(auditApi);
        }

        @ParameterizedTest
        @ValueSource(ints = {255, 32769, 0, -5})
        void failsWhenMaxOutputTokensIsOutsideTheConfiguredRange(int maxOutputTokens) {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, request(true, 25000, maxOutputTokens, 1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown))
                            .isEqualTo(InterpretationErrorCode.LLM_PROVIDER_MAX_OUTPUT_OUT_OF_RANGE));
            verifyNoInteractions(auditApi);
        }

        @ParameterizedTest
        @ValueSource(ints = {1000, 120000})
        void acceptsTheTimeoutBoundaries(int timeoutMs) {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            UpdateLlmProviderRequest request = request(true, timeoutMs, 4096, 1);
            when(providers.find("openai")).thenReturn(Optional.of(config(false, 1, null)));
            when(providers.updateIfRevisionMatches("openai", changeOf(request), KEY_VALUE, ADMIN, NOW))
                    .thenReturn(Optional.of(config(true, 2, KEY_VALUE)));

            assertThat(useCase.execute(ADMIN, "openai", KEY, request).revision()).isEqualTo(2);
        }
    }

    @Nested
    class WhenRetriedWithTheSameKey {

        @Test
        void returnsTheStoredResultWithoutChangingOrAuditingAgain() {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            when(providers.find("openai")).thenReturn(Optional.of(config(true, 2, KEY_VALUE)));

            LlmProviderResponse response = useCase.execute(ADMIN, "openai", KEY, enableRequest(1));

            assertThat(response.revision()).isEqualTo(2);
            assertThat(response.enabled()).isTrue();
            verify(providers, never()).updateIfRevisionMatches(any(), any(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void failsWithKeyReusedWhenThePayloadDiffersFromTheStoredResult() {
            when(providers.find("openai")).thenReturn(Optional.of(config(true, 2, KEY_VALUE)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, request(true, 30000, 4096, 1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown)).isEqualTo(CommonErrorCode.IDEMPOTENCY_KEY_REUSED));
            verifyNoInteractions(auditApi);
        }

        @Test
        void failsWithKeyReusedWhenTheRevisionDoesNotFollowTheStoredResult() {
            when(providers.find("openai")).thenReturn(Optional.of(config(true, 5, KEY_VALUE)));

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, enableRequest(1)))
                    .satisfies(thrown -> assertThat(errorOf(thrown)).isEqualTo(CommonErrorCode.IDEMPOTENCY_KEY_REUSED));
        }
    }

    @Nested
    class WhenAnotherWriterWinsTheRace {

        @Test
        void failsWithRevisionConflictWhenTheConditionalUpdateTouchesNoRow() {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            UpdateLlmProviderRequest request = enableRequest(1);
            when(providers.find("openai"))
                    .thenReturn(Optional.of(config(false, 1, null)))
                    .thenReturn(Optional.of(config(false, 2, UUID.randomUUID())));
            when(providers.updateIfRevisionMatches(eq("openai"), eq(changeOf(request)), eq(KEY_VALUE), eq(ADMIN), eq(NOW)))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, request))
                    .satisfies(thrown -> assertThat(errorOf(thrown))
                            .isEqualTo(InterpretationErrorCode.LLM_PROVIDER_REVISION_CONFLICT));
            verifyNoInteractions(auditApi);
        }

        @Test
        void returnsTheStoredResultWhenTheWinnerWasTheSameRetriedRequest() {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            UpdateLlmProviderRequest request = enableRequest(1);
            when(providers.find("openai"))
                    .thenReturn(Optional.of(config(false, 1, null)))
                    .thenReturn(Optional.of(config(true, 2, KEY_VALUE)));
            when(providers.updateIfRevisionMatches(eq("openai"), eq(changeOf(request)), eq(KEY_VALUE), eq(ADMIN), eq(NOW)))
                    .thenReturn(Optional.empty());

            LlmProviderResponse response = useCase.execute(ADMIN, "openai", KEY, request);

            assertThat(response.revision()).isEqualTo(2);
            verifyNoInteractions(auditApi);
        }

        @Test
        void failsWithNotFoundWhenTheRowVanishesDuringTheRace() {
            environment.setProperty(OPENAI_ENV, KEY_SECRET);
            UpdateLlmProviderRequest request = enableRequest(1);
            when(providers.find("openai"))
                    .thenReturn(Optional.of(config(false, 1, null)))
                    .thenReturn(Optional.empty());
            when(providers.updateIfRevisionMatches(eq("openai"), eq(changeOf(request)), eq(KEY_VALUE), eq(ADMIN), eq(NOW)))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> useCase.execute(ADMIN, "openai", KEY, request))
                    .satisfies(thrown ->
                            assertThat(errorOf(thrown)).isEqualTo(InterpretationErrorCode.LLM_PROVIDER_NOT_FOUND));
        }
    }
}
