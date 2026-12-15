package vn.t3tarot.api.interpretation.providerconfig.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.interpretation.providerconfig.LlmProviderIntegrationTest;

class LlmProviderControllerTest extends LlmProviderIntegrationTest {

    private static final String PATH = "/admin/llm-providers";
    private static final String OPENAI_PATH = PATH + "/openai";

    private MockHttpServletRequestBuilder putRequest(String path, String bearer, UUID key, String body) {
        MockHttpServletRequestBuilder request = put(path)
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        return key == null ? request : request.header(IdempotencyKey.HEADER_NAME, key.toString());
    }

    private ResultActions adminPut(UUID adminId, String path, UUID key, String body) throws Exception {
        return mockMvc.perform(putRequest(path, adminBearer(adminId), key, body));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private void assertNothingChanged(UUID adminId) {
        assertThat(revisionOf("openai")).isEqualTo(1);
        assertThat(isEnabled("openai")).isFalse();
        assertThat(auditCountOf(adminId)).isZero();
    }

    @Nested
    class WhenListing {

        @Test
        void returns401WhenThereIsNoToken() throws Exception {
            mockMvc.perform(get(PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("error.auth.unauthenticated"));
        }

        @Test
        void returns403ForARegularUser() throws Exception {
            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, userBearer(UUID.randomUUID())))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.auth.forbidden"))
                    .andExpect(jsonPath("$.message").doesNotExist());
        }

        @Test
        void returns403WhenTheTokenHasNoRoleClaim() throws Exception {
            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(UUID.randomUUID())))
                    .andExpect(status().isForbidden());
        }

        @Test
        void listsTheSeededProvidersByPriorityAllDisabled() throws Exception {
            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, adminBearer(UUID.randomUUID())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].code").value("openai"))
                    .andExpect(jsonPath("$[0].model").value("gpt-6-luna"))
                    .andExpect(jsonPath("$[0].timeoutMs").value(25000))
                    .andExpect(jsonPath("$[0].maxOutputTokens").value(4096))
                    .andExpect(jsonPath("$[0].priority").value(1))
                    .andExpect(jsonPath("$[0].apiKeyEnv").value("LLM_OPENAI_API_KEY"))
                    .andExpect(jsonPath("$[0].revision").value(1))
                    .andExpect(jsonPath("$[1].code").value("claude"))
                    .andExpect(jsonPath("$[1].model").value("claude-haiku-5-5"))
                    .andExpect(jsonPath("$[2].code").value("deepseek"))
                    .andExpect(jsonPath("$[2].model").value("deepseek-flash"))
                    .andExpect(jsonPath("$[?(@.enabled == true)]").isEmpty());
        }

        @Test
        void reportsKeyPresenceButNeverTheKeyValue() throws Exception {
            String body = bodyOf(mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, adminBearer(UUID.randomUUID())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].keyPresent").value(true))
                    .andExpect(jsonPath("$[1].keyPresent").value(false))
                    .andExpect(jsonPath("$[2].keyPresent").value(false))
                    .andExpect(jsonPath("$[0].apiKey").doesNotExist())
                    .andExpect(jsonPath("$[0].key").doesNotExist()));

            assertThat(body).doesNotContain(OPENAI_KEY_VALUE);
        }
    }

    @Nested
    class WhenUpdatingAccess {

        @Test
        void returns401WhenThereIsNoToken() throws Exception {
            mockMvc.perform(put(OPENAI_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .content(enableOpenAiBody(1)))
                    .andExpect(status().isUnauthorized());

            assertThat(revisionOf("openai")).isEqualTo(1);
        }

        @Test
        void returns403AndChangesNothingForARegularUser() throws Exception {
            UUID userId = UUID.randomUUID();

            mockMvc.perform(putRequest(OPENAI_PATH, userBearer(userId), UUID.randomUUID(), enableOpenAiBody(1)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.auth.forbidden"));

            assertNothingChanged(userId);
        }
    }

    @Nested
    class WhenUpdatingAsAdmin {

        @Test
        void enablesTheProviderAndStoresTheAdminBumpsTheRevisionAndAudits() throws Exception {
            UUID adminId = UUID.randomUUID();
            UUID key = UUID.randomUUID();

            mockMvc.perform(putRequest(OPENAI_PATH, adminBearer(adminId), key, enableOpenAiBody(1)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("openai"))
                    .andExpect(jsonPath("$.enabled").value(true))
                    .andExpect(jsonPath("$.revision").value(2))
                    .andExpect(jsonPath("$.keyPresent").value(true))
                    .andExpect(jsonPath("$.updatedBy").value(adminId.toString()))
                    .andExpect(jsonPath("$.updatedAt").isNotEmpty());

            DocumentContext row = JsonPath.parse(scalar(
                    String.class, "SELECT to_jsonb(c) FROM llm_provider_config c WHERE c.code = ?", "openai"));
            assertThat(row.read("$.enabled", Boolean.class)).isTrue();
            assertThat(row.read("$.revision", Integer.class)).isEqualTo(2);
            assertThat(row.read("$.updated_by", String.class)).isEqualTo(adminId.toString());
            assertThat(row.read("$.last_idempotency_key", String.class)).isEqualTo(key.toString());

            assertThat(auditCountOf(adminId)).isEqualTo(1);
            DocumentContext audit = JsonPath.parse(scalar(
                    String.class, "SELECT to_jsonb(a) FROM audit_log a WHERE a.actor_id = ?", adminId.toString()));
            assertThat(audit.read("$.actor_type", String.class)).isEqualTo("STAFF");
            assertThat(audit.read("$.action", String.class)).isEqualTo("LLM_PROVIDER_UPDATED");
            assertThat(audit.read("$.entity_type", String.class)).isEqualTo("LLM_PROVIDER");
            assertThat(audit.read("$.entity_id", String.class)).isEqualTo("openai");
            assertThat(audit.read("$.request_id", String.class)).isNotBlank();
            assertThat(audit.read("$.details", Map.class)).isEqualTo(Map.of("enabled", "false->true", "revision", "2"));
            assertThat(audit.jsonString()).doesNotContain(OPENAI_KEY_VALUE);
        }

        @Test
        void editsModelTimeoutMaxOutputAndPriorityOfADisabledProviderWithoutAKey() throws Exception {
            UUID adminId = UUID.randomUUID();

            mockMvc.perform(putRequest(
                            PATH + "/claude",
                            adminBearer(adminId),
                            UUID.randomUUID(),
                            putBody(false, "claude-haiku-5-6", 40000, 2048, 7, "LLM_CLAUDE_API_KEY", 1)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(false))
                    .andExpect(jsonPath("$.model").value("claude-haiku-5-6"))
                    .andExpect(jsonPath("$.timeoutMs").value(40000))
                    .andExpect(jsonPath("$.maxOutputTokens").value(2048))
                    .andExpect(jsonPath("$.priority").value(7))
                    .andExpect(jsonPath("$.keyPresent").value(false))
                    .andExpect(jsonPath("$.revision").value(2));
        }

        @Test
        void disablesAnEnabledProviderEvenWhenItsKeyVariableIsGone() throws Exception {
            UUID adminId = UUID.randomUUID();
            jdbcClient.sql("UPDATE llm_provider_config SET enabled = true WHERE code = 'claude'").update();

            mockMvc.perform(putRequest(
                            PATH + "/claude",
                            adminBearer(adminId),
                            UUID.randomUUID(),
                            putBody(false, "claude-haiku-5-5", 25000, 4096, 2, "LLM_CLAUDE_API_KEY", 1)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(false));

            assertThat(isEnabled("claude")).isFalse();
        }

        @Test
        void listsOnlyTheEnabledProviderAsEnabledAfterwards() throws Exception {
            UUID adminId = UUID.randomUUID();
            adminPut(adminId, OPENAI_PATH, UUID.randomUUID(), enableOpenAiBody(1)).andExpect(status().isOk());

            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, adminBearer(adminId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.enabled == true)].code").value(List.of("openai")));
        }
    }

    @Nested
    class WhenUpdateIsRejected {

        @Test
        void returns422AndChangesNothingWhenEnablingAProviderWhoseKeyVariableIsEmpty() throws Exception {
            UUID adminId = UUID.randomUUID();

            adminPut(adminId, PATH + "/claude", UUID.randomUUID(),
                            putBody(true, "claude-haiku-5-5", 25000, 4096, 2, "LLM_CLAUDE_API_KEY", 1))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("error.llm_provider.key_not_present"));

            assertThat(isEnabled("claude")).isFalse();
            assertThat(revisionOf("claude")).isEqualTo(1);
            assertThat(auditCountOf(adminId)).isZero();
        }

        @Test
        void returns409WhenTheRevisionIsStale() throws Exception {
            UUID adminId = UUID.randomUUID();
            adminPut(adminId, OPENAI_PATH, UUID.randomUUID(), enableOpenAiBody(1)).andExpect(status().isOk());

            adminPut(adminId, OPENAI_PATH, UUID.randomUUID(),
                            putBody(false, "gpt-6-luna", 25000, 4096, 1, "LLM_OPENAI_API_KEY", 1))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("error.llm_provider.revision_conflict"))
                    .andExpect(jsonPath("$.message").doesNotExist());

            assertThat(isEnabled("openai")).isTrue();
            assertThat(revisionOf("openai")).isEqualTo(2);
            assertThat(auditCountOf(adminId)).isEqualTo(1);
        }

        @Test
        void returns404ForAnUnknownProvider() throws Exception {
            UUID adminId = UUID.randomUUID();

            adminPut(adminId, PATH + "/codex", UUID.randomUUID(), enableOpenAiBody(1))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("error.llm_provider.not_found"));

            assertThat(auditCountOf(adminId)).isZero();
        }

        @Test
        void returns422WhenTheTimeoutIsOutsideTheConfiguredRange() throws Exception {
            UUID adminId = UUID.randomUUID();

            adminPut(adminId, OPENAI_PATH, UUID.randomUUID(),
                            putBody(true, "gpt-6-luna", 500, 4096, 1, "LLM_OPENAI_API_KEY", 1))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("error.llm_provider.timeout_out_of_range"));

            assertNothingChanged(adminId);
        }

        @Test
        void returns422WhenMaxOutputTokensIsOutsideTheConfiguredRange() throws Exception {
            UUID adminId = UUID.randomUUID();

            adminPut(adminId, OPENAI_PATH, UUID.randomUUID(),
                            putBody(true, "gpt-6-luna", 25000, 99999, 1, "LLM_OPENAI_API_KEY", 1))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("error.llm_provider.max_output_out_of_range"));

            assertNothingChanged(adminId);
        }

        @Test
        void returns400WithFieldErrorsWhenTheModelIsBlankAndRevisionIsMissing() throws Exception {
            UUID adminId = UUID.randomUUID();
            String body = """
                    {"enabled": true, "model": " ", "timeoutMs": 25000, "maxOutputTokens": 4096, "priority": 1,
                     "apiKeyEnv": "LLM_OPENAI_API_KEY"}
                    """;

            String response = bodyOf(adminPut(adminId, OPENAI_PATH, UUID.randomUUID(), body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid")));

            assertThat(JsonPath.<List<String>>read(response, "$.errors[*].field")).contains("model", "revision");
            assertNothingChanged(adminId);
        }

        @Test
        void returns400WhenTheKeyVariableNameCouldPointAtAnotherSecret() throws Exception {
            UUID adminId = UUID.randomUUID();

            String response = bodyOf(adminPut(adminId, OPENAI_PATH, UUID.randomUUID(),
                            putBody(true, "gpt-6-luna", 25000, 4096, 1, "DB_PASSWORD", 1))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid")));

            assertThat(JsonPath.<List<String>>read(response, "$.errors[?(@.field == 'apiKeyEnv')].code"))
                    .containsExactly("error.invalid_param.invalid_format");
            assertThat(response).doesNotContain("DB_PASSWORD");
            assertNothingChanged(adminId);
        }

        @Test
        void returns400WhenThePriorityIsOutsideTheAllowedRange() throws Exception {
            UUID adminId = UUID.randomUUID();

            adminPut(adminId, OPENAI_PATH, UUID.randomUUID(),
                            putBody(true, "gpt-6-luna", 25000, 4096, 0, "LLM_OPENAI_API_KEY", 1))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("priority"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.out_of_range"));

            assertNothingChanged(adminId);
        }

        @Test
        void returns400WhenTheBodyIsNotJson() throws Exception {
            adminPut(UUID.randomUUID(), OPENAI_PATH, UUID.randomUUID(), "not json")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_request.malformed"));
        }

        @Test
        void returns400WhenTheIdempotencyKeyIsMissing() throws Exception {
            UUID adminId = UUID.randomUUID();

            adminPut(adminId, OPENAI_PATH, null, enableOpenAiBody(1))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_missing"));

            assertNothingChanged(adminId);
        }

        @Test
        void returns400WhenTheIdempotencyKeyIsNotAUuid() throws Exception {
            UUID adminId = UUID.randomUUID();

            mockMvc.perform(put(OPENAI_PATH)
                            .header(HttpHeaders.AUTHORIZATION, adminBearer(adminId))
                            .header(IdempotencyKey.HEADER_NAME, "not-a-uuid")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(enableOpenAiBody(1)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_invalid"));

            assertNothingChanged(adminId);
        }
    }

    @Nested
    class WhenRetriedWithTheSameIdempotencyKey {

        @Test
        void returnsTheSameResultWithoutASecondChangeOrAuditEntry() throws Exception {
            UUID adminId = UUID.randomUUID();
            UUID key = UUID.randomUUID();
            String first = bodyOf(adminPut(adminId, OPENAI_PATH, key, enableOpenAiBody(1)).andExpect(status().isOk()));

            String second = bodyOf(adminPut(adminId, OPENAI_PATH, key, enableOpenAiBody(1)).andExpect(status().isOk()));

            assertThat(second).isEqualTo(first);
            assertThat(revisionOf("openai")).isEqualTo(2);
            assertThat(auditCountOf(adminId)).isEqualTo(1);
        }

        @Test
        void returns422WhenTheSameKeyCarriesADifferentPayload() throws Exception {
            UUID adminId = UUID.randomUUID();
            UUID key = UUID.randomUUID();
            adminPut(adminId, OPENAI_PATH, key, enableOpenAiBody(1)).andExpect(status().isOk());

            adminPut(adminId, OPENAI_PATH, key, putBody(true, "gpt-6-luna", 30000, 4096, 1, "LLM_OPENAI_API_KEY", 1))
                    .andExpect(status().is(422))
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_reused"));

            assertThat(revisionOf("openai")).isEqualTo(2);
            assertThat(auditCountOf(adminId)).isEqualTo(1);
        }
    }
}
