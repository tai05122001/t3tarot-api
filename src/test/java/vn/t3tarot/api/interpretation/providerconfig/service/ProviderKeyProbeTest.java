package vn.t3tarot.api.interpretation.providerconfig.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProviderKeyProbeTest {

    private final MockEnvironment environment = new MockEnvironment();
    private final ProviderKeyProbe probe = new ProviderKeyProbe(environment);

    @Test
    void reportsPresentWhenTheVariableHasAValue() {
        environment.setProperty("LLM_OPENAI_API_KEY", "sk-test-secret-value");

        assertThat(probe.isPresent("LLM_OPENAI_API_KEY")).isTrue();
    }

    @Test
    void reportsAbsentWhenTheVariableIsUnset() {
        assertThat(probe.isPresent("LLM_OPENAI_API_KEY")).isFalse();
    }

    @Test
    void reportsAbsentWhenTheVariableIsEmptyOrBlank() {
        environment.setProperty("LLM_CLAUDE_API_KEY", "");
        environment.setProperty("LLM_DEEPSEEK_API_KEY", "   ");

        assertThat(probe.isPresent("LLM_CLAUDE_API_KEY")).isFalse();
        assertThat(probe.isPresent("LLM_DEEPSEEK_API_KEY")).isFalse();
    }
}
