package vn.t3tarot.api.reading.dailycard.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.TestJwtFactory;

class DailyCardControllerTest extends ApiIntegrationTest {

    private static final String PATH = "/readings/daily";
    private static final Instant NOON_NOV_21_VN = Instant.parse("2026-11-21T05:00:00Z");
    private static final Instant LAST_MILLI_NOV_21_VN = Instant.parse("2026-11-21T16:59:59.999Z");
    private static final Instant FIRST_MILLI_NOV_22_VN = Instant.parse("2026-11-21T17:00:00Z");
    private static final Instant ELEVEN_PM_UTC_NOV_21 = Instant.parse("2026-11-21T23:00:00Z");
    private static final String NOT_AUTHENTICATED = "error.auth.unauthenticated";

    @BeforeEach
    void provideContent() {
        ensureActiveContent();
    }

    private MockHttpServletRequestBuilder drawRequest(UUID userId, String idempotencyKey) {
        return post(PATH)
                .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                .header(IdempotencyKey.HEADER_NAME, idempotencyKey);
    }

    private ResultActions draw(UUID userId) throws Exception {
        return mockMvc.perform(drawRequest(userId, UUID.randomUUID().toString()));
    }

    private ResultActions drawWithKey(UUID userId, UUID key) throws Exception {
        return mockMvc.perform(drawRequest(userId, key.toString()));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private int readingCount(UUID userId) {
        return scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId);
    }

    private int auditCount(UUID userId) {
        return scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", userId.toString());
    }

    private int cardRowCount(UUID userId) {
        return scalar(
                Integer.class,
                "SELECT count(*) FROM reading_card rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?",
                userId);
    }

    @Nested
    class WhenUserHasNoDailyCardToday {

        @Test
        void drawsOneCardAndStoresReadingCardSnapshotAndAudit() throws Exception {
            clock.freezeAt(NOON_NOV_21_VN);
            UUID userId = createUser("BLOCKED", 7, "ACTIVE");
            UUID key = UUID.randomUUID();

            String body = bodyOf(drawWithKey(userId, key)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("DRAWN"))
                    .andExpect(jsonPath("$.drawDate").value("2026-11-21")));

            UUID readingId = UUID.fromString(JsonPath.read(body, "$.readingId"));
            int cardId = JsonPath.read(body, "$.card.id");
            boolean isReversed = JsonPath.read(body, "$.card.isReversed");
            assertThat(cardId).isBetween(0, 77);
            assertThat((String) JsonPath.read(body, "$.card.code")).isNotBlank();

            DocumentContext reading = rowJson("SELECT to_jsonb(r) FROM reading r WHERE r.id = ?", readingId);
            assertThat(reading.read("$.user_id", String.class)).isEqualTo(userId.toString());
            assertThat(reading.read("$.kind", String.class)).isEqualTo("DAILY");
            assertThat(reading.read("$.spread_type", String.class)).isEqualTo("ONE_CARD");
            assertThat(reading.read("$.topic", String.class)).isEqualTo("GENERAL");
            assertThat(reading.read("$.status", String.class)).isEqualTo("DRAWN");
            assertThat(reading.read("$.reversal_mode", String.class)).isEqualTo("BLOCKED");
            assertThat(reading.read("$.deck_id", String.class)).isEqualTo("rws");
            assertThat(reading.read("$.content_version_id", Integer.class)).isEqualTo(fixtureContentVersionId());
            assertThat(reading.read("$.idempotency_key", String.class)).isEqualTo(key.toString());
            assertThat(reading.read("$.interpret_attempts", Integer.class)).isZero();
            assertThat(reading.read("$.followup_count", Integer.class)).isZero();
            assertThat(reading.read("$.draw_date", String.class)).isEqualTo("2026-11-21");
            for (String nullColumn : List.of("time_frame", "model", "prompt_version", "lease_owner", "lease_until",
                    "result_source", "quota_week_start", "content_purged_at")) {
                assertThat(reading.read("$." + nullColumn, Object.class)).as(nullColumn).isNull();
            }
            assertThat(instantAt(reading, "drawn_at")).isEqualTo(NOON_NOV_21_VN);
            assertThat(instantAt(reading, "created_at")).isEqualTo(NOON_NOV_21_VN);
            assertThat(instantAt(reading, "question_expires_at")).isEqualTo(NOON_NOV_21_VN.plus(Duration.ofDays(7)));

            DocumentContext card = rowJson(
                    "SELECT to_jsonb(rc) FROM reading_card rc WHERE rc.reading_id = ?", readingId);
            assertThat(cardRowCount(userId)).isEqualTo(1);
            assertThat(card.read("$.position", String.class)).isEqualTo("DAILY");
            assertThat(card.read("$.position_index", Integer.class)).isZero();
            assertThat(card.read("$.card_id", Integer.class)).isEqualTo(cardId);
            assertThat(card.read("$.is_reversed", Boolean.class)).isEqualTo(isReversed);
            assertThat(card.read("$.deck_id", String.class)).isEqualTo("rws");
            assertThat(card.read("$.picked_index", Object.class)).isNull();

            assertThat(auditCount(userId)).isEqualTo(1);
            DocumentContext audit = rowJson("SELECT to_jsonb(a) FROM audit_log a WHERE a.actor_id = ?", userId.toString());
            assertThat(audit.read("$.actor_type", String.class)).isEqualTo("USER");
            assertThat(audit.read("$.action", String.class)).isEqualTo("DRAW_CREATED");
            assertThat(audit.read("$.entity_type", String.class)).isEqualTo("READING");
            assertThat(audit.read("$.entity_id", String.class)).isEqualTo(readingId.toString());
            assertThat(audit.read("$.request_id", String.class)).isNotBlank();
            assertThat(audit.read("$.details", Map.class)).isEqualTo(Map.of("kind", "DAILY"));
            assertThat(scalar(Integer.class, "SELECT count(*) FROM reading_content WHERE reading_id = ?", readingId))
                    .isZero();
        }

        @Test
        void usesTheRetentionDaysOfTheUserForQuestionExpiry() throws Exception {
            clock.freezeAt(NOON_NOV_21_VN);
            UUID userId = createUser("OFF", 30, "ACTIVE");

            draw(userId).andExpect(status().isCreated());

            DocumentContext reading = rowJson("SELECT to_jsonb(r) FROM reading r WHERE r.user_id = ?", userId);
            assertThat(instantAt(reading, "question_expires_at")).isEqualTo(NOON_NOV_21_VN.plus(Duration.ofDays(30)));
        }

        @Test
        void exposesOnlyTheDocumentedFields() throws Exception {
            UUID userId = createUser();

            draw(userId)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.length()").value(4))
                    .andExpect(jsonPath("$.card.length()").value(3))
                    .andExpect(jsonPath("$.userId").doesNotExist())
                    .andExpect(jsonPath("$.reversalMode").doesNotExist())
                    .andExpect(jsonPath("$.deckId").doesNotExist());
        }

        @Test
        void givesDifferentUsersTheirOwnReading() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();

            String bodyA = bodyOf(draw(userA).andExpect(status().isCreated()));
            String bodyB = bodyOf(draw(userB).andExpect(status().isCreated()));

            assertThat((String) JsonPath.read(bodyA, "$.readingId"))
                    .isNotEqualTo(JsonPath.read(bodyB, "$.readingId"));
            assertThat(readingCount(userA)).isEqualTo(1);
            assertThat(readingCount(userB)).isEqualTo(1);
        }

        @Test
        void ignoresAUserIdSentByTheClient() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();

            mockMvc.perform(drawRequest(userA, UUID.randomUUID().toString()).param("userId", userB.toString()))
                    .andExpect(status().isCreated());

            assertThat(readingCount(userA)).isEqualTo(1);
            assertThat(readingCount(userB)).isZero();
        }
    }

    @Nested
    class WhenCalledAgainTheSameDay {

        @Test
        void returnsTheSameCardWithoutNewRowsWhenKeyDiffers() throws Exception {
            clock.freezeAt(NOON_NOV_21_VN);
            UUID userId = createUser();
            String first = bodyOf(draw(userId).andExpect(status().isCreated()));

            clock.freezeAt(LAST_MILLI_NOV_21_VN);
            String second = bodyOf(draw(userId).andExpect(status().isOk()));

            assertThat(second).isEqualTo(first);
            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(cardRowCount(userId)).isEqualTo(1);
            assertThat(auditCount(userId)).isEqualTo(1);
        }

        @Test
        void returnsTheSameCardWhenTheKeyIsRetried() throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            String first = bodyOf(drawWithKey(userId, key).andExpect(status().isCreated()));

            String retry = bodyOf(drawWithKey(userId, key).andExpect(status().isOk()));

            assertThat(retry).isEqualTo(first);
            assertThat(readingCount(userId)).isEqualTo(1);
        }

        @Test
        void keepsTheSnapshotWhenTheUserChangesReversalModeAfterwards() throws Exception {
            UUID userId = createUser("BLOCKED");
            String first = bodyOf(draw(userId).andExpect(status().isCreated()));
            execute("UPDATE app_user SET reversal_mode = 'OFF' WHERE id = ?", userId);

            String second = bodyOf(draw(userId).andExpect(status().isOk()));

            assertThat(second).isEqualTo(first);
            assertThat(scalar(String.class, "SELECT reversal_mode FROM reading WHERE user_id = ?", userId))
                    .isEqualTo("BLOCKED");
        }

        @Test
        void rejectsAKeyAlreadyUsedForAnotherDayWithoutDrawing() throws Exception {
            clock.freezeAt(NOON_NOV_21_VN);
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            drawWithKey(userId, key).andExpect(status().isCreated());

            clock.freezeAt(FIRST_MILLI_NOV_22_VN);
            drawWithKey(userId, key)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_reused"));

            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(auditCount(userId)).isEqualTo(1);
        }
    }

    @Nested
    class OnTheDayBoundaryInVietnamTime {

        private String drawAt(UUID userId, Instant instant, int expectedStatus) throws Exception {
            clock.freezeAt(instant);
            return bodyOf(draw(userId).andExpect(status().is(expectedStatus)));
        }

        @Test
        void treatsTheLastMillisecondBeforeMidnightAsThePreviousDay() throws Exception {
            UUID userId = createUser();

            String body = drawAt(userId, LAST_MILLI_NOV_21_VN, 201);

            assertThat((String) JsonPath.read(body, "$.drawDate")).isEqualTo("2026-11-21");
        }

        @Test
        void startsANewDayAtMidnightExactly() throws Exception {
            UUID userId = createUser();
            String before = drawAt(userId, LAST_MILLI_NOV_21_VN, 201);

            String after = drawAt(userId, FIRST_MILLI_NOV_22_VN, 201);

            assertThat((String) JsonPath.read(after, "$.drawDate")).isEqualTo("2026-11-22");
            assertThat((String) JsonPath.read(after, "$.readingId"))
                    .isNotEqualTo(JsonPath.read(before, "$.readingId"));
            assertThat(readingCount(userId)).isEqualTo(2);
            assertThat(auditCount(userId)).isEqualTo(2);
        }

        @Test
        void keepsTheOldDayCardWhenTheClockIsStillBeforeMidnight() throws Exception {
            UUID userId = createUser();
            String first = drawAt(userId, LAST_MILLI_NOV_21_VN, 201);
            drawAt(userId, FIRST_MILLI_NOV_22_VN, 201);

            String replay = drawAt(userId, LAST_MILLI_NOV_21_VN, 200);

            assertThat(replay).isEqualTo(first);
            assertThat(readingCount(userId)).isEqualTo(2);
        }

        @Test
        void followsVietnamDateEvenWhenUtcDateIsStillThePreviousDay() throws Exception {
            UUID userId = createUser();

            String body = drawAt(userId, ELEVEN_PM_UTC_NOV_21, 201);

            assertThat(LocalDate.parse(JsonPath.read(body, "$.drawDate"))).isEqualTo(LocalDate.of(2026, 11, 22));
        }
    }

    @Nested
    class WhenTheClientReportsAnotherTimeOrZone {

        @Test
        void stillUsesVietnamTime() throws Exception {
            clock.freezeAt(ELEVEN_PM_UTC_NOV_21);
            UUID userId = createUser();

            mockMvc.perform(drawRequest(userId, UUID.randomUUID().toString())
                            .header("Time-Zone", "Pacific/Auckland")
                            .header("X-Timezone", "America/Los_Angeles")
                            .header("X-Client-Time", "2026-11-20T08:00:00-08:00")
                            .header(HttpHeaders.DATE, "Fri, 20 Nov 2026 16:00:00 GMT")
                            .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US")
                            .param("date", "2026-11-20")
                            .param("timezone", "UTC"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.drawDate").value("2026-11-22"));
        }
    }

    @Nested
    class AppliesTheReversalModeOfTheUser {

        private static final int SAMPLE_USERS = 80;

        @Test
        void neverReversesACardWhenModeIsOff() throws Exception {
            for (int index = 0; index < SAMPLE_USERS; index++) {
                UUID userId = createUser("OFF");
                draw(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.card.isReversed").value(false));
                assertThat(scalar(Boolean.class, "SELECT bool_or(is_reversed) FROM reading_card rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?", userId))
                        .isFalse();
            }
        }

        @Test
        void producesBothUprightAndReversedCardsWhenModeIsBlocked() throws Exception {
            int reversed = 0;
            for (int index = 0; index < SAMPLE_USERS; index++) {
                UUID userId = createUser("BLOCKED");
                String body = bodyOf(draw(userId).andExpect(status().isCreated()));
                boolean isReversed = JsonPath.read(body, "$.card.isReversed");
                if (isReversed) {
                    reversed++;
                }
            }

            assertThat(reversed).isBetween(1, SAMPLE_USERS - 1);
        }

        @Test
        void refusesWithoutDrawingWhenModeIsOpposite() throws Exception {
            UUID userId = createUser("OPPOSITE");

            draw(userId)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.daily_card.reversal_mode_unsupported"));

            assertThat(readingCount(userId)).isZero();
            assertThat(auditCount(userId)).isZero();
        }

        @Test
        void stillReturnsTheEarlierCardWhenModeBecameOppositeAfterDrawing() throws Exception {
            UUID userId = createUser("OFF");
            String first = bodyOf(draw(userId).andExpect(status().isCreated()));
            execute("UPDATE app_user SET reversal_mode = 'OPPOSITE' WHERE id = ?", userId);

            String second = bodyOf(draw(userId).andExpect(status().isOk()));

            assertThat(second).isEqualTo(first);
        }
    }

    @Nested
    class WhenPublishedContentIsMissing {

        @Test
        void refusesAndCreatesNothingWhenNoMeaningIsPublishedForTheOrientation() throws Exception {
            UUID userId = createUser("OFF");
            setFixtureMeaningStatus("UPRIGHT", "DRAFT");
            try {
                draw(userId)
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("error.daily_card.content_unavailable"));
            } finally {
                setFixtureMeaningStatus("UPRIGHT", "PUBLISHED");
            }

            assertThat(readingCount(userId)).isZero();
            assertThat(cardRowCount(userId)).isZero();
            assertThat(auditCount(userId)).isZero();
        }

        @Test
        void ignoresMissingContentOfTheOrientationThatWasNotDrawn() throws Exception {
            UUID userId = createUser("OFF");
            setFixtureMeaningStatus("REVERSED", "DRAFT");
            try {
                draw(userId).andExpect(status().isCreated());
            } finally {
                setFixtureMeaningStatus("REVERSED", "PUBLISHED");
            }

            assertThat(readingCount(userId)).isEqualTo(1);
        }

        @Test
        void refusesWhenNoContentVersionIsActive() throws Exception {
            UUID userId = createUser("OFF");
            setFixtureContentVersionStatus("RETIRED");
            try {
                draw(userId)
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("error.daily_card.content_unavailable"));
            } finally {
                setFixtureContentVersionStatus("ACTIVE");
            }

            assertThat(readingCount(userId)).isZero();
        }

        @Test
        void stillReturnsAnExistingCardWhenContentWentAwayAfterDrawing() throws Exception {
            UUID userId = createUser("OFF");
            String first = bodyOf(draw(userId).andExpect(status().isCreated()));
            setFixtureContentVersionStatus("RETIRED");
            try {
                String second = bodyOf(draw(userId).andExpect(status().isOk()));
                assertThat(second).isEqualTo(first);
            } finally {
                setFixtureContentVersionStatus("ACTIVE");
            }
        }
    }

    @Nested
    class WhenAccessTokenIsNotValid {

        @Test
        void rejectsARequestWithoutToken() throws Exception {
            mockMvc.perform(post(PATH).header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void rejectsAnExpiredToken() throws Exception {
            UUID userId = createUser();
            TestJwtFactory.Claims expired = TestJwtFactory.validClaims()
                    .withSubject(userId.toString())
                    .withLifetime(Duration.ofMinutes(-5));

            mockMvc.perform(post(PATH)
                            .header(HttpHeaders.AUTHORIZATION, bearerWith(expired))
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));

            assertThat(readingCount(userId)).isZero();
        }

        @Test
        void rejectsATokenSignedByAnotherKey() throws Exception {
            UUID userId = createUser();
            String forged = TestJwtFactory.untrustedToken(
                    TestJwtFactory.validClaims().withSubject(userId.toString()));

            mockMvc.perform(post(PATH)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + forged)
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));

            assertThat(readingCount(userId)).isZero();
        }

        @Test
        void rejectsATokenWhoseSubjectIsNotAUserId() throws Exception {
            String token = bearerWith(TestJwtFactory.validClaims().withSubject("not-a-uuid"));

            mockMvc.perform(post(PATH)
                            .header(HttpHeaders.AUTHORIZATION, token)
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }
    }

    @Nested
    class WhenIdempotencyKeyIsNotValid {

        @Test
        void rejectsAMissingKeyWithoutDrawing() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_missing"));

            assertThat(readingCount(userId)).isZero();
        }

        @ParameterizedTest
        @ValueSource(strings = {"not-a-uuid", "1234", "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a1"})
        void rejectsAMalformedKeyWithoutDrawing(String key) throws Exception {
            UUID userId = createUser();

            mockMvc.perform(drawRequest(userId, key))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_invalid"));

            assertThat(readingCount(userId)).isZero();
        }
    }

    @Nested
    class WhenAccountIsNotActive {

        @ParameterizedTest
        @ValueSource(strings = {"LOCKED", "DELETED"})
        void refusesAnAccountThatIsNotActive(String accountStatus) throws Exception {
            UUID userId = createUser("BLOCKED", 7, accountStatus);

            draw(userId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("error.auth.forbidden"));

            assertThat(readingCount(userId)).isZero();
        }

        @Test
        void refusesATokenOfAUserThatDoesNotExist() throws Exception {
            draw(UUID.randomUUID())
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.auth.forbidden"));
        }
    }

    @Nested
    class WhenMethodIsWrong {

        @Test
        void rejectsGet() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("error.http.method_not_allowed"));
        }
    }

    private DocumentContext rowJson(String sql, Object param) {
        String json = jdbcClient.sql(sql).param(param).query(String.class).single();
        return JsonPath.parse(json);
    }

    private static Instant instantAt(DocumentContext row, String column) {
        return OffsetDateTime.parse(row.read("$." + column, String.class)).toInstant();
    }

    private void execute(String sql, Object... params) {
        jdbcClient.sql(sql).params(params).update();
    }
}
