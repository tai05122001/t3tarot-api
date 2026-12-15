package vn.t3tarot.api.content.kbadmin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.TestJwtFactory;

public abstract class KbAdminIntegrationTest extends ApiIntegrationTest {

    protected static final String LABEL_PREFIX = "kbadmin-";
    protected static final String VERSIONS_PATH = "/admin/content/versions";
    protected static final UUID ADMIN_ID = UUID.fromString("5b0d6c1e-2f3a-4b8c-9d7e-0a1b2c3d4e5f");
    protected static final int SENSITIVE_CARD_ID = 13;
    protected static final int PLAIN_CARD_ID = 22;
    protected static final int CARD_COUNT = 78;
    protected static final int SEGMENTS_PER_TOPIC = CARD_COUNT * 2;

    private boolean fixtureWasActive;

    @BeforeEach
    void isolateContentVersions() {
        fixtureWasActive = Boolean.TRUE.equals(jdbcClient
                .sql("SELECT EXISTS (SELECT 1 FROM content_version WHERE label = :label AND status = 'ACTIVE')")
                .param("label", FIXTURE_LABEL)
                .query(Boolean.class)
                .single());
        jdbcClient.sql("UPDATE content_version SET status = 'RETIRED' WHERE status = 'ACTIVE'").update();
    }

    @AfterEach
    void removeCreatedVersions() {
        jdbcClient.sql("""
                        DELETE FROM card_meaning WHERE content_version_id IN
                            (SELECT id FROM content_version WHERE label LIKE :prefix)
                        """)
                .param("prefix", LABEL_PREFIX + "%")
                .update();
        jdbcClient.sql("DELETE FROM content_version WHERE label LIKE :prefix")
                .param("prefix", LABEL_PREFIX + "%")
                .update();
        jdbcClient.sql("UPDATE content_version SET status = 'RETIRED' WHERE status = 'ACTIVE'").update();
        if (fixtureWasActive) {
            jdbcClient.sql("UPDATE content_version SET status = 'ACTIVE' WHERE label = :label")
                    .param("label", FIXTURE_LABEL)
                    .update();
        }
    }

    protected int createVersion(String status) {
        String label = LABEL_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        return jdbcClient.sql("""
                        INSERT INTO content_version (label, status, activated_at)
                        VALUES (:label, :status, CASE WHEN :status = 'DRAFT' THEN NULL ELSE now() END)
                        RETURNING id
                        """)
                .param("label", label)
                .param("status", status)
                .query(Integer.class)
                .single();
    }

    protected void seedMeanings(int versionId, String topic, String status) {
        jdbcClient.sql("""
                        INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, keywords, body,
                                                  senses, status, drafted_by, reviewed_by, reviewed_at, published_at)
                        SELECT :versionId, c.id, o.orientation, :topic, ARRAY['keyword one', 'keyword two'],
                               'body text of the meaning',
                               CAST('[{"type":"CORE","meaning":"first sense text"},{"type":"OTHER","meaning":"second sense text"}]' AS jsonb),
                               :status, 'ai-draft',
                               CASE WHEN :status = 'DRAFT' THEN NULL ELSE 'seed-reviewer' END,
                               CASE WHEN :status = 'DRAFT' THEN NULL ELSE now() END,
                               CASE WHEN :status = 'PUBLISHED' THEN now() ELSE NULL END
                        FROM card c CROSS JOIN (VALUES ('UPRIGHT'), ('REVERSED')) AS o (orientation)
                        """)
                .param("versionId", versionId)
                .param("topic", topic)
                .param("status", status)
                .update();
    }

    protected long meaningId(int versionId, int cardId, String orientation) {
        return jdbcClient.sql("""
                        SELECT id FROM card_meaning
                        WHERE content_version_id = :versionId AND card_id = :cardId
                          AND orientation = :orientation AND topic = 'GENERAL'
                        """)
                .param("versionId", versionId)
                .param("cardId", cardId)
                .param("orientation", orientation)
                .query(Long.class)
                .single();
    }

    protected String meaningStatus(long meaningId) {
        return scalar(String.class, "SELECT status FROM card_meaning WHERE id = ?", meaningId);
    }

    protected int meaningCount(int versionId, String status) {
        return scalar(
                Integer.class,
                "SELECT count(*) FROM card_meaning WHERE content_version_id = ? AND status = ?",
                versionId,
                status);
    }

    protected String versionStatus(int versionId) {
        return scalar(String.class, "SELECT status FROM content_version WHERE id = ?", versionId);
    }

    protected int auditCount(String action) {
        return scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE action = ? AND actor_id = ?", action,
                ADMIN_ID.toString());
    }

    protected static String adminBearer() {
        return bearerWithRoles(ADMIN_ID, "ADMIN");
    }

    protected static String bearerWithRoles(UUID subject, String... roles) {
        TestJwtFactory.Claims claims = TestJwtFactory.validClaims().withSubject(subject.toString());
        return "Bearer " + TestJwtFactory.trustedTokenWithRoles(claims, List.of(roles));
    }

    protected ResultActions getAsAdmin(String path, String... queryParams) throws Exception {
        MockHttpServletRequestBuilder request = get(path).header(HttpHeaders.AUTHORIZATION, adminBearer());
        for (int index = 0; index < queryParams.length; index += 2) {
            request.param(queryParams[index], queryParams[index + 1]);
        }
        return mockMvc.perform(request);
    }

    protected ResultActions postAsAdmin(String path, String jsonBody) throws Exception {
        return mockMvc.perform(postRequest(path, jsonBody)
                .header(HttpHeaders.AUTHORIZATION, adminBearer())
                .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()));
    }

    protected MockHttpServletRequestBuilder postRequest(String path, String jsonBody) {
        MockHttpServletRequestBuilder request = post(path);
        if (jsonBody != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(jsonBody);
        }
        return request;
    }

    protected static String meaningsPath(int versionId) {
        return VERSIONS_PATH + "/" + versionId + "/meanings";
    }

    protected static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
