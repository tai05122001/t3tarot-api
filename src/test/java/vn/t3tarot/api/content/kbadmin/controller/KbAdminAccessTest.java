package vn.t3tarot.api.content.kbadmin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.content.kbadmin.KbAdminIntegrationTest;

class KbAdminAccessTest extends KbAdminIntegrationTest {

    private static final String FORBIDDEN = "error.auth.forbidden";
    private static final String UNAUTHENTICATED = "error.auth.unauthenticated";
    private static final UUID SOME_USER = UUID.fromString("0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");

    private MockHttpServletRequestBuilder request(String method, String path) {
        return MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path)
                .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                .contentType("application/json")
                .content("{}");
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/admin/content/versions",
        "GET,/admin/content/versions/1/coverage",
        "POST,/admin/content/versions/1/activate",
        "GET,/admin/content/versions/1/meanings",
        "GET,/admin/content/versions/1/meanings/1",
        "POST,/admin/content/versions/1/meanings/1/approve",
        "POST,/admin/content/versions/1/meanings/1/publish",
        "POST,/admin/content/versions/1/meanings/bulk-approve",
        "POST,/admin/content/versions/1/meanings/bulk-publish"
    })
    void rejectsRequestsWithoutToken(String method, String path) throws Exception {
        mockMvc.perform(request(method, path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(UNAUTHENTICATED));
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/admin/content/versions",
        "GET,/admin/content/versions/1/coverage",
        "POST,/admin/content/versions/1/activate",
        "GET,/admin/content/versions/1/meanings",
        "GET,/admin/content/versions/1/meanings/1",
        "POST,/admin/content/versions/1/meanings/1/approve",
        "POST,/admin/content/versions/1/meanings/1/publish",
        "POST,/admin/content/versions/1/meanings/bulk-approve",
        "POST,/admin/content/versions/1/meanings/bulk-publish"
    })
    void rejectsUserRoleWithForbidden(String method, String path) throws Exception {
        mockMvc.perform(request(method, path)
                        .header(HttpHeaders.AUTHORIZATION, bearerWithRoles(SOME_USER, "USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(FORBIDDEN));
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/admin/content/versions",
        "POST,/admin/content/versions/1/activate",
        "POST,/admin/content/versions/1/meanings/bulk-approve"
    })
    void rejectsLookAlikeRolesAndTokenWithoutRolesWithForbidden(String method, String path) throws Exception {
        mockMvc.perform(request(method, path)
                        .header(HttpHeaders.AUTHORIZATION, bearerWithRoles(SOME_USER, "admin", "ROLE_ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(FORBIDDEN));
        mockMvc.perform(request(method, path).header(HttpHeaders.AUTHORIZATION, bearerFor(SOME_USER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(FORBIDDEN));
    }

    @Test
    void allowsAdminRole() throws Exception {
        getAsAdmin(VERSIONS_PATH).andExpect(status().isOk());
    }

    @Test
    void doesNotChangeAnythingWhenUserRoleCallsActivate() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");

        mockMvc.perform(request("POST", VERSIONS_PATH + "/" + versionId + "/activate")
                        .header(HttpHeaders.AUTHORIZATION, bearerWithRoles(SOME_USER, "USER")))
                .andExpect(status().isForbidden());

        assertThat(versionStatus(versionId)).isEqualTo("DRAFT");
    }
}
