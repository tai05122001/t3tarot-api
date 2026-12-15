package vn.t3tarot.api;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import vn.t3tarot.api.common.security.TestJwtFactory;
import vn.t3tarot.api.common.web.RequestIdFilter;

@SpringBootTest(
        properties = {
            "t3tarot.security.jwt.issuer=" + TestJwtFactory.ISSUER,
            "t3tarot.security.jwt.audience=" + TestJwtFactory.AUDIENCE,
            "t3tarot.identity.password-hash-strength=4",
            "t3tarot.security.rate-limit.enabled=false",
            "t3tarot.verification-mail.enabled=false",
            "t3tarot.verification-mail.async.enabled=false"
        })
@Import({TestcontainersConfiguration.class, ApiIntegrationTest.TestClockConfig.class})
public abstract class ApiIntegrationTest {

    public static final String FIXTURE_LABEL = "test-fixture";
    public static final String FIXTURE_AUTHOR = "fixture";

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        registry.add("t3tarot.security.jwt.public-key", TestJwtFactory::trustedPublicKeyBase64);
        registry.add("t3tarot.identity.private-key", TestJwtFactory::trustedPrivateKeyBase64);
        registry.add("t3tarot.security.jwt.public-key-location", () -> "");
        registry.add("t3tarot.identity.private-key-location", () -> "");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {

        @Bean
        @Primary
        SettableClock settableClock() {
            return new SettableClock();
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    protected JdbcClient jdbcClient;

    @Autowired
    private RequestIdFilter requestIdFilter;

    @Autowired
    protected SettableClock clock;

    protected MockMvc mockMvc;

    @BeforeEach
    protected void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(requestIdFilter)
                .apply(springSecurity())
                .build();
        clock.followSystemTime();
    }

    @AfterEach
    protected void restoreSystemTime() {
        clock.followSystemTime();
    }

    protected UUID createUser(String reversalMode, int questionRetentionDays, String status) {
        UUID userId = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO app_user (id, reversal_mode, question_retention_days, status)
                        VALUES (:id, :reversalMode, :retentionDays, :status)
                        """)
                .param("id", userId)
                .param("reversalMode", reversalMode)
                .param("retentionDays", questionRetentionDays)
                .param("status", status)
                .update();
        return userId;
    }

    protected UUID createUser(String reversalMode) {
        return createUser(reversalMode, 7, "ACTIVE");
    }

    protected UUID createUser() {
        return createUser("BLOCKED");
    }

    protected static String bearerFor(UUID userId) {
        TestJwtFactory.Claims claims = TestJwtFactory.validClaims().withSubject(userId.toString());
        return "Bearer " + TestJwtFactory.trustedToken(claims);
    }

    protected static String bearerWith(TestJwtFactory.Claims claims) {
        return "Bearer " + TestJwtFactory.trustedToken(claims);
    }

    protected int ensureActiveContent() {
        jdbcClient.sql("""
                        INSERT INTO content_version (label, status, activated_at)
                        VALUES (:label, 'ACTIVE', now())
                        ON CONFLICT (label) DO UPDATE SET status = 'ACTIVE'
                        """)
                .param("label", FIXTURE_LABEL)
                .update();
        int contentVersionId = fixtureContentVersionId();
        jdbcClient.sql("""
                        INSERT INTO card_meaning (content_version_id, card_id, orientation, topic, body, status,
                                                  drafted_by, reviewed_by, reviewed_at, published_at)
                        SELECT :contentVersionId, c.id, o.orientation, 'GENERAL', 'fixture text', 'PUBLISHED',
                               :author, :author, now(), now()
                        FROM card c CROSS JOIN (VALUES ('UPRIGHT'), ('REVERSED')) AS o (orientation)
                        ON CONFLICT (content_version_id, card_id, orientation, topic)
                        DO UPDATE SET status = 'PUBLISHED'
                        """)
                .param("contentVersionId", contentVersionId)
                .param("author", FIXTURE_AUTHOR)
                .update();
        return contentVersionId;
    }

    protected int fixtureContentVersionId() {
        return jdbcClient.sql("SELECT id FROM content_version WHERE label = :label")
                .param("label", FIXTURE_LABEL)
                .query(Integer.class)
                .single();
    }

    protected void setFixtureMeaningStatus(String orientation, String status) {
        jdbcClient.sql("""
                        UPDATE card_meaning SET status = :status
                        WHERE content_version_id = :contentVersionId AND orientation = :orientation
                        """)
                .param("status", status)
                .param("contentVersionId", fixtureContentVersionId())
                .param("orientation", orientation)
                .update();
    }

    protected void setFixtureContentVersionStatus(String status) {
        jdbcClient.sql("UPDATE content_version SET status = :status WHERE label = :label")
                .param("status", status)
                .param("label", FIXTURE_LABEL)
                .update();
    }

    protected <T> T scalar(Class<T> type, String sql, Object... params) {
        return jdbcClient.sql(sql).params(params).query(type).single();
    }
}
