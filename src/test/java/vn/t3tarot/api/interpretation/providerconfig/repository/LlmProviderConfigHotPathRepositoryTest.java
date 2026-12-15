package vn.t3tarot.api.interpretation.providerconfig.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import vn.t3tarot.api.interpretation.providerconfig.LlmProviderIntegrationTest;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderChange;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderConfig;

class LlmProviderConfigHotPathRepositoryTest extends LlmProviderIntegrationTest {

    private static final Instant AT = Instant.parse("2026-12-02T05:00:00Z");

    @Autowired
    private LlmProviderConfigHotPathRepository repository;

    private static LlmProviderChange change(boolean enabled, int expectedRevision) {
        return new LlmProviderChange(enabled, "gpt-6-luna", 25000, 4096, 1, "LLM_OPENAI_API_KEY", expectedRevision);
    }

    @Nested
    class Seed {

        @Test
        void containsOpenAiClaudeAndDeepSeekAllDisabledInPriorityOrder() {
            assertThat(repository.findAll())
                    .extracting(LlmProviderConfig::code)
                    .containsExactly("openai", "claude", "deepseek");
            assertThat(repository.findAll()).noneMatch(LlmProviderConfig::enabled);
            assertThat(repository.findEnabled()).isEmpty();
        }

        @Test
        void hasNoCodexProvider() {
            assertThat(repository.find("codex")).isEmpty();
        }

        @Test
        void usesOnlyEnvironmentVariableNamesAndNeverAKeyValue() {
            assertThat(repository.findAll())
                    .extracting(LlmProviderConfig::apiKeyEnv)
                    .containsExactly("LLM_OPENAI_API_KEY", "LLM_CLAUDE_API_KEY", "LLM_DEEPSEEK_API_KEY");
        }
    }

    @Nested
    class Updating {

        @Test
        void changesTheRowAndBumpsTheRevisionWhenTheRevisionMatches() {
            UUID admin = UUID.randomUUID();
            UUID key = UUID.randomUUID();

            Optional<LlmProviderConfig> updated =
                    repository.updateIfRevisionMatches("openai", change(true, 1), key, admin, AT);

            assertThat(updated).isPresent();
            assertThat(updated.get().enabled()).isTrue();
            assertThat(updated.get().revision()).isEqualTo(2);
            assertThat(updated.get().lastIdempotencyKey()).isEqualTo(key);
            assertThat(updated.get().updatedBy()).isEqualTo(admin);
            assertThat(updated.get().updatedAt()).isEqualTo(AT);
            assertThat(repository.findEnabled()).extracting(LlmProviderConfig::code).containsExactly("openai");
        }

        @Test
        void touchesNothingWhenTheRevisionIsStale() {
            Optional<LlmProviderConfig> updated =
                    repository.updateIfRevisionMatches("openai", change(true, 7), UUID.randomUUID(), UUID.randomUUID(), AT);

            assertThat(updated).isEmpty();
            assertThat(repository.find("openai").orElseThrow().revision()).isEqualTo(1);
            assertThat(repository.find("openai").orElseThrow().enabled()).isFalse();
        }

        @Test
        void touchesNothingForAnUnknownCode() {
            assertThat(repository.updateIfRevisionMatches("codex", change(true, 1), UUID.randomUUID(), UUID.randomUUID(), AT))
                    .isEmpty();
        }
    }

    @Nested
    class Constraints {

        @Test
        void rejectsAnApiKeyVariableOutsideTheLlmPrefix() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("UPDATE llm_provider_config SET api_key_env = 'DB_PASSWORD' WHERE code = 'openai'")
                            .update())
                    .isInstanceOf(DataAccessException.class);
        }

        @Test
        void rejectsAProviderCodeOutsideTheAllowedList() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("""
                                    INSERT INTO llm_provider_config (code, model, timeout_ms, max_output_tokens, priority, api_key_env)
                                    VALUES ('codex', 'gpt-5.3-codex', 25000, 4096, 4, 'LLM_CODEX_API_KEY')
                                    """)
                            .update())
                    .isInstanceOf(DataAccessException.class);
        }

        @Test
        void rejectsABlankModel() {
            assertThatThrownBy(() -> jdbcClient
                            .sql("UPDATE llm_provider_config SET model = '  ' WHERE code = 'openai'")
                            .update())
                    .isInstanceOf(DataAccessException.class);
        }
    }
}
