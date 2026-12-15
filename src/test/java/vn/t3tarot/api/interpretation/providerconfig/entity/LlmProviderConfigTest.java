package vn.t3tarot.api.interpretation.providerconfig.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LlmProviderConfigTest {

    private static final LlmProviderConfig CURRENT = new LlmProviderConfig(
            "openai", true, "gpt-6-luna", 25000, 4096, 1, "LLM_OPENAI_API_KEY", 2, UUID.randomUUID(), null, Instant.EPOCH);

    private static LlmProviderChange change(boolean enabled, String model, int expectedRevision) {
        return new LlmProviderChange(enabled, model, 25000, 4096, 1, "LLM_OPENAI_API_KEY", expectedRevision);
    }

    @Test
    void isTheResultOfAChangeWithTheSameValuesAndThePreviousRevision() {
        assertThat(CURRENT.isResultOf(change(true, "gpt-6-luna", 1))).isTrue();
    }

    @Test
    void isNotTheResultWhenTheRevisionDoesNotFollow() {
        assertThat(CURRENT.isResultOf(change(true, "gpt-6-luna", 2))).isFalse();
    }

    @Test
    void isNotTheResultWhenAnyValueDiffers() {
        assertThat(CURRENT.isResultOf(change(false, "gpt-6-luna", 1))).isFalse();
        assertThat(CURRENT.isResultOf(change(true, "other", 1))).isFalse();
        assertThat(CURRENT.isResultOf(new LlmProviderChange(true, "gpt-6-luna", 1000, 4096, 1, "LLM_OPENAI_API_KEY", 1)))
                .isFalse();
        assertThat(CURRENT.isResultOf(new LlmProviderChange(true, "gpt-6-luna", 25000, 256, 1, "LLM_OPENAI_API_KEY", 1)))
                .isFalse();
        assertThat(CURRENT.isResultOf(new LlmProviderChange(true, "gpt-6-luna", 25000, 4096, 9, "LLM_OPENAI_API_KEY", 1)))
                .isFalse();
        assertThat(CURRENT.isResultOf(new LlmProviderChange(true, "gpt-6-luna", 25000, 4096, 1, "LLM_OTHER_API_KEY", 1)))
                .isFalse();
    }
}
