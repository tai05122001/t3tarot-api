package vn.t3tarot.api.interpretation.providerconfig;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.security.TestJwtFactory;

public abstract class LlmProviderIntegrationTest extends ApiIntegrationTest {

    public static final String OPENAI_KEY_VALUE = "sk-test-secret-value-do-not-leak";

    @DynamicPropertySource
    static void providerKeys(DynamicPropertyRegistry registry) {
        registry.add("LLM_OPENAI_API_KEY", () -> OPENAI_KEY_VALUE);
        registry.add("LLM_CLAUDE_API_KEY", () -> "");
        registry.add("LLM_DEEPSEEK_API_KEY", () -> "");
    }

    @BeforeEach
    protected void resetProviderSeed() {
        jdbcClient.sql("""
                        UPDATE llm_provider_config c
                        SET enabled = false, model = v.model, timeout_ms = 25000, max_output_tokens = 4096,
                            priority = v.priority, api_key_env = v.env, revision = 1,
                            last_idempotency_key = NULL, updated_by = NULL, updated_at = now()
                        FROM (VALUES ('openai', 'gpt-6-luna', 1, 'LLM_OPENAI_API_KEY'),
                                     ('claude', 'claude-haiku-5-5', 2, 'LLM_CLAUDE_API_KEY'),
                                     ('deepseek', 'deepseek-flash', 3, 'LLM_DEEPSEEK_API_KEY'))
                             AS v (code, model, priority, env)
                        WHERE c.code = v.code
                        """)
                .update();
    }

    protected static String adminBearer(UUID adminId) {
        TestJwtFactory.Claims claims = TestJwtFactory.validClaims().withSubject(adminId.toString());
        return bearerWithRoles(claims, List.of("ADMIN"));
    }

    protected static String userBearer(UUID userId) {
        TestJwtFactory.Claims claims = TestJwtFactory.validClaims().withSubject(userId.toString());
        return bearerWithRoles(claims, List.of("USER"));
    }

    private static String bearerWithRoles(TestJwtFactory.Claims claims, List<String> roles) {
        return "Bearer " + TestJwtFactory.trustedTokenWithRoles(claims, roles);
    }

    protected static String putBody(
            boolean enabled, String model, int timeoutMs, int maxOutputTokens, int priority, String apiKeyEnv, int revision) {
        return """
                {"enabled": %s, "model": "%s", "timeoutMs": %d, "maxOutputTokens": %d, "priority": %d,
                 "apiKeyEnv": "%s", "revision": %d}
                """
                .formatted(enabled, model, timeoutMs, maxOutputTokens, priority, apiKeyEnv, revision);
    }

    protected static String enableOpenAiBody(int revision) {
        return putBody(true, "gpt-6-luna", 25000, 4096, 1, "LLM_OPENAI_API_KEY", revision);
    }

    protected int revisionOf(String code) {
        return scalar(Integer.class, "SELECT revision FROM llm_provider_config WHERE code = ?", code);
    }

    protected boolean isEnabled(String code) {
        return scalar(Boolean.class, "SELECT enabled FROM llm_provider_config WHERE code = ?", code);
    }

    protected int auditCountOf(UUID adminId) {
        return scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", adminId.toString());
    }
}
