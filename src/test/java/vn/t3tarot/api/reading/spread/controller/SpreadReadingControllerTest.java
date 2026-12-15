package vn.t3tarot.api.reading.spread.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.TestJwtFactory;
import vn.t3tarot.api.credit.CreditIntegrationTest;
import vn.t3tarot.api.credit.CreditTestProperties;

class SpreadReadingControllerTest extends CreditIntegrationTest {

    private static final String PATH = "/readings";
    private static final String QUESTION = "Placeholder question";
    private static final List<Integer> PICKS = List.of(3, 12, 25, 40, 55, 60, 77);
    private static final String NOT_AUTHENTICATED = "error.auth.unauthenticated";
    private static final String INSUFFICIENT = "error.credit.insufficient_balance";

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void provideContent() {
        ensureActiveContent();
    }

    private static Map<String, Object> validBody(String spreadType, int cardCount) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("spreadType", spreadType);
        body.put("topic", "LOVE");
        body.put("horizon", "ONE_MONTH");
        body.put("question", QUESTION);
        body.put("questionLimit", 1);
        body.put("picked", PICKS.subList(0, cardCount));
        return body;
    }

    private static Map<String, Object> threeCardBody() {
        return validBody("THREE_CARD", 3);
    }

    private static Map<String, Object> with(Map<String, Object> body, String field, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>(body);
        if (value == null) {
            copy.remove(field);
        } else {
            copy.put(field, value);
        }
        return copy;
    }

    private MockHttpServletRequestBuilder request(UUID userId, String key, String json) {
        MockHttpServletRequestBuilder builder = post(PATH)
                .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
        return key == null ? builder : builder.header(IdempotencyKey.HEADER_NAME, key);
    }

    private ResultActions create(UUID userId, UUID key, Map<String, Object> body) throws Exception {
        return mockMvc.perform(request(userId, key.toString(), jsonMapper.writeValueAsString(body)));
    }

    private ResultActions create(UUID userId, Map<String, Object> body) throws Exception {
        return create(userId, UUID.randomUUID(), body);
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private UUID userOnDayOne(String reversalMode, int retentionDays, String status) {
        UUID userId = createUser(reversalMode, retentionDays, status);
        jdbcClient.sql("UPDATE app_user SET created_at = :createdAt WHERE id = :id")
                .param("createdAt", OffsetDateTime.ofInstant(REGISTERED_ON_DAY_1, ZoneOffset.UTC))
                .param("id", userId)
                .update();
        clock.freezeAt(noonOf(day(1)));
        return userId;
    }

    private UUID userOnDayOne() {
        return userOnDayOne("BLOCKED", 7, "ACTIVE");
    }

    private void fundWallet(UUID userId, long free, long paid) throws Exception {
        mockMvc.perform(get("/credits/wallet").header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                .andExpect(status().isOk());
        setBalances(userId, free, paid);
    }

    private int readingCount(UUID userId) {
        return scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId);
    }

    private int cardRowCount(UUID userId) {
        return scalar(
                Integer.class,
                "SELECT count(*) FROM reading_card rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?",
                userId);
    }

    private int contentRowCount(UUID userId) {
        return scalar(
                Integer.class,
                "SELECT count(*) FROM reading_content rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?",
                userId);
    }

    private int auditCount(UUID userId) {
        return scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", userId.toString());
    }

    private void assertNothingStoredNorCharged(UUID userId) {
        assertThat(readingCount(userId)).isZero();
        assertThat(cardRowCount(userId)).isZero();
        assertThat(contentRowCount(userId)).isZero();
        assertThat(auditCount(userId)).isZero();
        assertThat(countLedger(userId, "DEBIT")).isZero();
    }

    private DocumentContext rowJson(String sql, Object param) {
        String json = jdbcClient.sql(sql).param(param).query(String.class).single();
        return JsonPath.parse(json);
    }

    private static Instant instantAt(DocumentContext row, String column) {
        return OffsetDateTime.parse(row.read("$." + column, String.class)).toInstant();
    }

    private List<Map<String, Object>> cardRows(UUID readingId) {
        return jdbcClient.sql("""
                        SELECT position_index, position, card_id, is_reversed, picked_index, deck_id
                        FROM reading_card WHERE reading_id = :readingId ORDER BY position_index
                        """)
                .param("readingId", readingId)
                .query()
                .listOfRows();
    }

    @Nested
    class WhenTheCallerIsNotAllowed {

        @Test
        void rejectsARequestWithoutToken() throws Exception {
            mockMvc.perform(post(PATH)
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(threeCardBody())))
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
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(threeCardBody())))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));

            assertNothingStoredNorCharged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"LOCKED", "DELETED"})
        void refusesAnAccountThatIsNotActiveAndStoresNothing(String accountStatus) throws Exception {
            UUID userId = createUser("BLOCKED", 7, accountStatus);

            create(userId, threeCardBody())
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.auth.forbidden"));

            assertNothingStoredNorCharged(userId);
        }

        @Test
        void neverTakesTheUserFromTheBody() throws Exception {
            UUID caller = createUser();
            UUID other = createUser();
            Map<String, Object> body = with(threeCardBody(), "userId", other.toString());

            int statusCode = create(caller, body).andReturn().getResponse().getStatus();

            assertThat(statusCode).isIn(201, 400);
            assertThat(readingCount(other)).isZero();
            assertThat(readingCount(caller)).isEqualTo(statusCode == 201 ? 1 : 0);
        }
    }

    @Nested
    class WhenTheRequestIsNotValid {

        private void assertRejected(UUID userId, ResultActions result, int httpStatus, String code) throws Exception {
            result.andExpect(status().is(httpStatus)).andExpect(jsonPath("$.code").value(code));
            assertNothingStoredNorCharged(userId);
        }

        @Test
        void rejectsAMissingIdempotencyKey() throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    mockMvc.perform(request(userId, null, jsonMapper.writeValueAsString(threeCardBody()))),
                    400,
                    "error.idempotency_key.is_missing");
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "12345", "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a1"})
        void rejectsAMalformedIdempotencyKey(String key) throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    mockMvc.perform(request(userId, key, jsonMapper.writeValueAsString(threeCardBody()))),
                    400,
                    "error.idempotency_key.is_invalid");
        }

        @Test
        void rejectsPickedIndexesThatRepeat() throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    create(userId, with(threeCardBody(), "picked", List.of(5, 9, 5))),
                    400,
                    "error.spread.picked_invalid");
        }

        @ParameterizedTest
        @CsvSource({"THREE_CARD,2", "THREE_CARD,4", "ONE_CARD,3", "FIVE_CARD,3", "SEVEN_CARD,6"})
        void rejectsAPickedListWhoseLengthIsNotTheNumberOfCards(String spreadType, int pickedCount) throws Exception {
            UUID userId = createUser();
            Map<String, Object> body = with(validBody(spreadType, 1), "picked", PICKS.subList(0, pickedCount));

            assertRejected(userId, create(userId, body), 400, "error.spread.picked_invalid");
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, 78, 1000})
        void rejectsAPickedIndexOutsideTheDeckAndNamesTheField(int index) throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "picked", List.of(1, 2, index)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors[0].field").value(startsWith("picked")))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.out_of_range"));

            assertNothingStoredNorCharged(userId);
        }

        @Test
        void rejectsMoreIndexesThanTheBiggestSpread() throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "picked", List.of(0, 1, 2, 3, 4, 5, 6, 7)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("picked"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range"));

            assertNothingStoredNorCharged(userId);
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 4, -1, 100})
        void rejectsAQuestionLimitOutsideTheRangeOfTheCreditModule(int questionLimit) throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    create(userId, with(threeCardBody(), "questionLimit", questionLimit)),
                    400,
                    "error.credit.question_limit_out_of_range");
        }

        @Test
        void rejectsAMissingQuestionLimit() throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "questionLimit", null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("questionLimit"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.is_missing"));

            assertNothingStoredNorCharged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "      ", "\t\n"})
        void rejectsABlankQuestion(String question) throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "question", question))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("question"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.is_missing"));

            assertNothingStoredNorCharged(userId);
        }

        @Test
        void rejectsAMissingQuestion() throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "question", null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("question"));

            assertNothingStoredNorCharged(userId);
        }

        @Test
        void rejectsAQuestionOverTheLimitWithoutEchoingIt() throws Exception {
            UUID userId = createUser();
            String tooLong = "x".repeat(501);

            String body = bodyOf(create(userId, with(threeCardBody(), "question", tooLong))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("question"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range")));

            assertThat(body).doesNotContain("xxxxx");
            assertNothingStoredNorCharged(userId);
        }

        @Test
        void acceptsAQuestionOfExactlyTheMaximumLength() throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "question", "x".repeat(500))).andExpect(status().isCreated());
        }

        @Test
        void rejectsAQuestionWithANullCharacter() throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "question", "bad" + (char) 0 + "text"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("question"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.invalid_format"));

            assertNothingStoredNorCharged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"spreadType", "topic", "horizon", "picked"})
        void rejectsAMissingRequiredField(String field) throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), field, null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors[0].field").value(field))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.is_missing"));

            assertNothingStoredNorCharged(userId);
        }

        @ParameterizedTest
        @CsvSource({
            "spreadType,TWO_CARD",
            "spreadType,three_card",
            "topic,MONEY",
            "horizon,ONE_YEAR",
            "horizon,1"
        })
        void rejectsAnUnknownEnumCode(String field, String value) throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    create(userId, with(threeCardBody(), field, value)),
                    400,
                    "error.invalid_request.malformed");
        }

        @Test
        void rejectsABodyThatIsNotJson() throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    mockMvc.perform(request(userId, UUID.randomUUID().toString(), "{not json")),
                    400,
                    "error.invalid_request.malformed");
        }

        @Test
        void rejectsAnEmptyBody() throws Exception {
            UUID userId = createUser();

            assertRejected(
                    userId,
                    mockMvc.perform(post(PATH)
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)),
                    400,
                    "error.invalid_request.malformed");
        }
    }

    @Nested
    class WhenTheBalanceIsTooLow {

        @Test
        void answersPaymentRequiredAndLeavesNoReadingBehind() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 5, 0);

            create(userId, validBody("ONE_CARD", 1))
                    .andExpect(status().isPaymentRequired())
                    .andExpect(jsonPath("$.code").value(INSUFFICIENT));

            assertNothingStoredNorCharged(userId);
            assertThat(freeBalanceOf(userId)).isEqualTo(5);
        }

        @Test
        void answersPaymentRequiredWhenOneTokenShort() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 14, 0);

            create(userId, threeCardBody()).andExpect(status().isPaymentRequired());

            assertNothingStoredNorCharged(userId);
            assertThat(freeBalanceOf(userId)).isEqualTo(14);
        }

        @Test
        void succeedsWhenTheBalanceEqualsThePrice() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 15, 0);

            create(userId, threeCardBody())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.balance").value(0));

            assertThat(freeBalanceOf(userId)).isZero();
        }

        @Test
        void countsThePaidBalanceToo() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 4, 11);

            create(userId, threeCardBody())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.balance").value(0));

            assertThat(freeBalanceOf(userId)).isZero();
            assertThat(paidBalanceOf(userId)).isZero();
        }

        @Test
        void spendsTheFreeBalanceBeforeThePaidBalance() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 4, 20);

            create(userId, validBody("ONE_CARD", 1))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.balance").value(14));

            assertThat(freeBalanceOf(userId)).isZero();
            assertThat(paidBalanceOf(userId)).isEqualTo(14);
        }

        @Test
        void refusesAPriceThatCoversOnlyTheFirstQuestionWhenMoreAreRequested() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 24, 0);

            create(userId, with(threeCardBody(), "questionLimit", 3)).andExpect(status().isPaymentRequired());

            assertNothingStoredNorCharged(userId);
        }
    }

    static Stream<Arguments> spreadCases() {
        return Stream.of(
                Arguments.of("ONE_CARD", 1, 10, List.of("POSITION_1")),
                Arguments.of("THREE_CARD", 3, 15, List.of("PAST", "PRESENT", "FUTURE")),
                Arguments.of(
                        "FIVE_CARD", 5, 20, List.of("PAST", "PRESENT", "NEAR_FUTURE", "ADVICE", "OUTCOME")),
                Arguments.of(
                        "SEVEN_CARD",
                        7,
                        25,
                        List.of(
                                "POSITION_1",
                                "POSITION_2",
                                "POSITION_3",
                                "POSITION_4",
                                "POSITION_5",
                                "POSITION_6",
                                "POSITION_7")));
    }

    @Nested
    class WhenTheReadingIsCreated {

        @ParameterizedTest(name = "{0}")
        @MethodSource("vn.t3tarot.api.reading.spread.controller.SpreadReadingControllerTest#spreadCases")
        void drawsStoresAndChargesEverySpreadType(String spreadType, int cardCount, int cost, List<String> positions)
                throws Exception {
            UUID userId = userOnDayOne();
            UUID key = UUID.randomUUID();

            String body = bodyOf(create(userId, key, validBody(spreadType, cardCount))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("DRAWN"))
                    .andExpect(jsonPath("$.spreadType").value(spreadType))
                    .andExpect(jsonPath("$.topic").value("LOVE"))
                    .andExpect(jsonPath("$.horizon").value("ONE_MONTH"))
                    .andExpect(jsonPath("$.questionLimit").value(1))
                    .andExpect(jsonPath("$.creditCost").value(cost))
                    .andExpect(jsonPath("$.balance").value(GRANT - cost))
                    .andExpect(jsonPath("$.cards.length()").value(cardCount)));

            UUID readingId = UUID.fromString(JsonPath.read(body, "$.readingId"));
            List<String> responsePositions = JsonPath.read(body, "$.cards[*].position");
            List<Integer> responseIds = JsonPath.read(body, "$.cards[*].id");
            List<String> responseCodes = JsonPath.read(body, "$.cards[*].code");
            assertThat(responsePositions).containsExactlyElementsOf(positions);
            assertThat(new HashSet<>(responseIds)).hasSize(cardCount).allMatch(id -> id >= 0 && id <= 77);
            assertThat(responseCodes).allMatch(code -> !code.isBlank());

            DocumentContext reading = rowJson("SELECT to_jsonb(r) FROM reading r WHERE r.id = ?", readingId);
            assertThat(reading.read("$.user_id", String.class)).isEqualTo(userId.toString());
            assertThat(reading.read("$.kind", String.class)).isEqualTo("SPREAD");
            assertThat(reading.read("$.spread_type", String.class)).isEqualTo(spreadType);
            assertThat(reading.read("$.topic", String.class)).isEqualTo("LOVE");
            assertThat(reading.read("$.time_frame", String.class)).isEqualTo("ONE_MONTH");
            assertThat(reading.read("$.status", String.class)).isEqualTo("DRAWN");
            assertThat(reading.read("$.reversal_mode", String.class)).isEqualTo("BLOCKED");
            assertThat(reading.read("$.deck_id", String.class)).isEqualTo("rws");
            assertThat(reading.read("$.content_version_id", Integer.class)).isEqualTo(fixtureContentVersionId());
            assertThat(reading.read("$.idempotency_key", String.class)).isEqualTo(key.toString());
            assertThat(reading.read("$.credit_cost", Integer.class)).isEqualTo(cost);
            assertThat(reading.read("$.price_version", String.class)).isEqualTo(CreditTestProperties.PRICE_VERSION);
            assertThat(reading.read("$.question_limit", Integer.class)).isEqualTo(1);
            assertThat(reading.read("$.followup_count", Integer.class)).isZero();
            assertThat(reading.read("$.draw_date", Object.class)).isNull();
            assertThat(reading.read("$.model", Object.class)).isNull();
            assertThat(reading.read("$.prompt_version", Object.class)).isNull();
            assertThat(reading.read("$.credit_refunded_at", Object.class)).isNull();
            assertThat(instantAt(reading, "drawn_at")).isEqualTo(noonOf(day(1)));
            assertThat(instantAt(reading, "created_at")).isEqualTo(noonOf(day(1)));
            assertThat(instantAt(reading, "question_expires_at")).isEqualTo(noonOf(day(1)).plus(Duration.ofDays(7)));

            List<Map<String, Object>> cards = cardRows(readingId);
            assertThat(cards).hasSize(cardCount);
            for (int index = 0; index < cardCount; index++) {
                Map<String, Object> row = cards.get(index);
                assertThat(((Number) row.get("position_index")).intValue()).isEqualTo(index);
                assertThat(row.get("position")).isEqualTo(positions.get(index));
                assertThat(((Number) row.get("card_id")).intValue()).isEqualTo(responseIds.get(index));
                assertThat(((Number) row.get("picked_index")).intValue()).isEqualTo(PICKS.get(index));
                assertThat(row.get("deck_id")).isEqualTo("rws");
                assertThat(row.get("is_reversed"))
                        .isEqualTo(JsonPath.read(body, "$.cards[" + index + "].isReversed"));
            }

            assertThat(scalar(
                            String.class,
                            "SELECT question_text FROM reading_content WHERE reading_id = ?",
                            readingId))
                    .isEqualTo(QUESTION);

            List<LedgerRow> ledger = ledgerOf(userId);
            assertThat(ledger).hasSize(2);
            assertThat(ledger.get(1))
                    .isEqualTo(new LedgerRow("DEBIT", -cost, -cost, 0, GRANT - cost, 1));
            assertThat(scalar(
                            UUID.class,
                            "SELECT reading_id FROM credit_ledger WHERE user_id = ? AND entry_type = 'DEBIT'",
                            userId))
                    .isEqualTo(readingId);
            assertThat(scalar(
                            String.class,
                            "SELECT idempotency_key::text FROM credit_ledger WHERE user_id = ? AND entry_type = 'DEBIT'",
                            userId))
                    .isEqualTo(key.toString());

            assertThat(auditCount(userId)).isEqualTo(1);
            DocumentContext audit =
                    rowJson("SELECT to_jsonb(a) FROM audit_log a WHERE a.actor_id = ?", userId.toString());
            assertThat(audit.read("$.action", String.class)).isEqualTo("DRAW_CREATED");
            assertThat(audit.read("$.entity_type", String.class)).isEqualTo("READING");
            assertThat(audit.read("$.entity_id", String.class)).isEqualTo(readingId.toString());
            assertThat(audit.read("$.details", Map.class))
                    .isEqualTo(Map.of("kind", "SPREAD", "spreadType", spreadType));
        }

        @ParameterizedTest
        @CsvSource({"1,15", "2,20", "3,25"})
        void addsTheSurchargeForEveryExtraQuestionPaidUpFront(int questionLimit, int expectedCost) throws Exception {
            UUID userId = userOnDayOne();

            String body = bodyOf(create(userId, with(threeCardBody(), "questionLimit", questionLimit))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.questionLimit").value(questionLimit))
                    .andExpect(jsonPath("$.creditCost").value(expectedCost))
                    .andExpect(jsonPath("$.balance").value(GRANT - expectedCost)));

            UUID readingId = UUID.fromString(JsonPath.read(body, "$.readingId"));
            DocumentContext reading = rowJson("SELECT to_jsonb(r) FROM reading r WHERE r.id = ?", readingId);
            assertThat(reading.read("$.question_limit", Integer.class)).isEqualTo(questionLimit);
            assertThat(reading.read("$.credit_cost", Integer.class)).isEqualTo(expectedCost);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT - expectedCost);
        }

        @ParameterizedTest
        @CsvSource({"LOVE", "CAREER", "FINANCE", "FAMILY_RELATIONSHIPS", "SELF", "GENERAL"})
        void acceptsEveryTopic(String topic) throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "topic", topic))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.topic").value(topic));
        }

        @ParameterizedTest
        @CsvSource({"ONE_WEEK", "ONE_MONTH", "THREE_MONTHS", "SIX_MONTHS"})
        void acceptsEveryHorizon(String horizon) throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "horizon", horizon))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.horizon").value(horizon));
        }

        @Test
        void neverReversesACardWhenTheUserTurnedReversalsOff() throws Exception {
            UUID userId = userOnDayOne("OFF", 7, "ACTIVE");
            fundWallet(userId, 500, 0);

            for (int round = 0; round < 10; round++) {
                String body = bodyOf(create(userId, validBody("SEVEN_CARD", 7)).andExpect(status().isCreated()));
                List<Boolean> reversed = JsonPath.read(body, "$.cards[*].isReversed");
                assertThat(reversed).containsOnly(false);
            }
        }

        @Test
        void usesTheRetentionDaysOfTheUserForQuestionExpiry() throws Exception {
            UUID userId = userOnDayOne("BLOCKED", 30, "ACTIVE");

            create(userId, threeCardBody()).andExpect(status().isCreated());

            DocumentContext reading = rowJson("SELECT to_jsonb(r) FROM reading r WHERE r.user_id = ?", userId);
            assertThat(instantAt(reading, "question_expires_at")).isEqualTo(noonOf(day(1)).plus(Duration.ofDays(30)));
        }

        @Test
        void storesTheQuestionWithoutLeadingAndTrailingWhitespace() throws Exception {
            UUID userId = createUser();

            create(userId, with(threeCardBody(), "question", "   padded question \n")).andExpect(status().isCreated());

            assertThat(scalar(
                            String.class,
                            "SELECT rc.question_text FROM reading_content rc JOIN reading r ON r.id = rc.reading_id"
                                    + " WHERE r.user_id = ?",
                            userId))
                    .isEqualTo("padded question");
        }

        @Test
        void answersWithOnlyTheDocumentedFieldsAndNeverTheDeckOrderOrTheQuestion() throws Exception {
            UUID userId = createUser();

            String body = bodyOf(create(userId, threeCardBody())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.length()").value(9))
                    .andExpect(jsonPath("$.cards[0].length()").value(4)));

            Map<String, Object> response = JsonPath.read(body, "$");
            assertThat(response.keySet())
                    .containsExactlyInAnyOrder(
                            "readingId",
                            "status",
                            "spreadType",
                            "topic",
                            "horizon",
                            "questionLimit",
                            "creditCost",
                            "balance",
                            "cards");
            assertThat(body)
                    .doesNotContain(QUESTION)
                    .doesNotContain("picked")
                    .doesNotContain("deck")
                    .doesNotContain("userId")
                    .doesNotContain("reversalMode")
                    .doesNotContain("priceVersion");
        }

        @Test
        void makesTheNewReadingVisibleInTheHistoryWithTheNeutralPositionsOfSevenCards() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 100, 0);
            String created = bodyOf(create(userId, validBody("SEVEN_CARD", 7)).andExpect(status().isCreated()));
            UUID readingId = UUID.fromString(JsonPath.read(created, "$.readingId"));

            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(1))
                    .andExpect(jsonPath("$.items[0].readingId").value(readingId.toString()))
                    .andExpect(jsonPath("$.items[0].kind").value("SPREAD"))
                    .andExpect(jsonPath("$.items[0].spreadType").value("SEVEN_CARD"))
                    .andExpect(jsonPath("$.items[0].topic").value("LOVE"))
                    .andExpect(jsonPath("$.items[0].timeFrame").value("ONE_MONTH"))
                    .andExpect(jsonPath("$.items[0].status").value("DRAWN"))
                    .andExpect(jsonPath("$.items[0].cards.length()").value(7))
                    .andExpect(jsonPath("$.items[0].cards[0].position").value("POSITION_1"))
                    .andExpect(jsonPath("$.items[0].cards[6].position").value("POSITION_7"));

            mockMvc.perform(get(PATH + "/" + readingId).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.spreadType").value("SEVEN_CARD"))
                    .andExpect(jsonPath("$.cards.length()").value(7))
                    .andExpect(jsonPath("$.content.question").value(QUESTION))
                    .andExpect(jsonPath("$.isContentPurged").value(false));
        }

        @Test
        void makesAFiveCardReadingVisibleInTheHistoryWithTheNamedPositions() throws Exception {
            UUID userId = createUser();
            String created = bodyOf(create(userId, validBody("FIVE_CARD", 5)).andExpect(status().isCreated()));
            UUID readingId = UUID.fromString(JsonPath.read(created, "$.readingId"));

            mockMvc.perform(get(PATH + "/" + readingId).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cards[0].position").value("PAST"))
                    .andExpect(jsonPath("$.cards[3].position").value("ADVICE"))
                    .andExpect(jsonPath("$.cards[4].position").value("OUTCOME"));
        }

        @Test
        void keepsTheReadingsOfTwoUsersApart() throws Exception {
            UUID first = createUser();
            UUID second = createUser();

            create(first, threeCardBody()).andExpect(status().isCreated());
            create(second, threeCardBody()).andExpect(status().isCreated());

            assertThat(readingCount(first)).isEqualTo(1);
            assertThat(readingCount(second)).isEqualTo(1);
            assertThat(freeBalanceOf(first)).isEqualTo(GRANT - 15);
            assertThat(freeBalanceOf(second)).isEqualTo(GRANT - 15);
        }
    }

    @Nested
    class WhenTheKeyIsSentAgain {

        @Test
        void returnsTheSameReadingWithoutDrawingOrChargingASecondTime() throws Exception {
            UUID userId = userOnDayOne();
            UUID key = UUID.randomUUID();
            String first = bodyOf(create(userId, key, threeCardBody())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.balance").value(GRANT - 15)));

            String second = bodyOf(create(userId, key, threeCardBody())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.balance").value(GRANT - 15)));

            assertThat(second).isEqualTo(first);
            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(cardRowCount(userId)).isEqualTo(3);
            assertThat(contentRowCount(userId)).isEqualTo(1);
            assertThat(auditCount(userId)).isEqualTo(1);
            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
            assertThat(freeBalanceOf(userId)).isEqualTo(GRANT - 15);
        }

        @Test
        void answersWithTheCurrentBalanceWhenTheWalletMovedOnInTheMeantime() throws Exception {
            UUID userId = userOnDayOne();
            UUID key = UUID.randomUUID();
            String first = bodyOf(create(userId, key, threeCardBody()).andExpect(status().isCreated()));
            create(userId, validBody("ONE_CARD", 1)).andExpect(status().isCreated());

            create(userId, key, threeCardBody())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.readingId").value((String) JsonPath.read(first, "$.readingId")))
                    .andExpect(jsonPath("$.balance").value(GRANT - 15 - 10));

            assertThat(countLedger(userId, "DEBIT")).isEqualTo(2);
        }

        @Test
        void stillReplaysWhenTheWalletCannotPayAnymore() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 15, 0);
            UUID key = UUID.randomUUID();
            create(userId, key, threeCardBody()).andExpect(status().isCreated());

            create(userId, key, threeCardBody())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.balance").value(0));

            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        }

        @Test
        void keepsReplayingAfterTheReadingIsMarkedRefunded() throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            String first = bodyOf(create(userId, key, threeCardBody()).andExpect(status().isCreated()));
            UUID readingId = UUID.fromString(JsonPath.read(first, "$.readingId"));
            jdbcClient.sql("UPDATE reading SET credit_refunded_at = :at WHERE id = :id")
                    .param("at", OffsetDateTime.now())
                    .param("id", readingId)
                    .update();

            create(userId, key, threeCardBody())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.creditCost").value(15));
        }

        @Test
        void rejectsTheKeyWithDifferentPickedCards() throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            create(userId, key, threeCardBody()).andExpect(status().isCreated());

            create(userId, key, with(threeCardBody(), "picked", List.of(3, 12, 26)))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_reused"));

            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        }

        @ParameterizedTest
        @CsvSource({"topic,CAREER", "horizon,SIX_MONTHS", "questionLimit,2"})
        void rejectsTheKeyWithAnotherTopicHorizonOrQuestionLimit(String field, String value) throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            create(userId, key, threeCardBody()).andExpect(status().isCreated());
            Object changed = field.equals("questionLimit") ? Integer.valueOf(value) : value;

            create(userId, key, with(threeCardBody(), field, changed))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_reused"));

            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        }

        @Test
        void rejectsTheKeyWithAnotherSpreadType() throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            create(userId, key, threeCardBody()).andExpect(status().isCreated());

            create(userId, key, validBody("FIVE_CARD", 5))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_reused"));

            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        }

        @Test
        void rejectsAKeyAlreadyUsedByTheDailyCard() throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            mockMvc.perform(post("/readings/daily")
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, key.toString()))
                    .andExpect(status().isCreated());

            create(userId, key, threeCardBody())
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_reused"));

            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(countLedger(userId, "DEBIT")).isZero();
        }

        @Test
        void neverShowsTheReadingOfAnotherUserWhoseKeyIsReused() throws Exception {
            UUID owner = createUser();
            UUID stranger = createUser();
            UUID key = UUID.randomUUID();
            String ownerBody = bodyOf(create(owner, key, threeCardBody()).andExpect(status().isCreated()));

            String strangerBody = bodyOf(create(stranger, key, threeCardBody()).andExpect(status().isCreated()));

            assertThat((String) JsonPath.read(strangerBody, "$.readingId"))
                    .isNotEqualTo(JsonPath.read(ownerBody, "$.readingId"));
            assertThat(readingCount(owner)).isEqualTo(1);
            assertThat(readingCount(stranger)).isEqualTo(1);
            assertThat(countLedger(owner, "DEBIT")).isEqualTo(1);
            assertThat(countLedger(stranger, "DEBIT")).isEqualTo(1);
        }

        @Test
        void allowsRetryingAKeyThatFailedForLackOfTokens() throws Exception {
            UUID userId = createUser();
            fundWallet(userId, 5, 0);
            UUID key = UUID.randomUUID();
            create(userId, key, threeCardBody()).andExpect(status().isPaymentRequired());
            setBalances(userId, 40, 0);

            create(userId, key, threeCardBody())
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.balance").value(25));

            assertThat(readingCount(userId)).isEqualTo(1);
        }
    }

    @Nested
    class WhenTheServerCannotDrawYet {

        @Test
        void answersUnavailableWhenNoContentVersionIsActive() throws Exception {
            UUID userId = createUser();
            setFixtureContentVersionStatus("RETIRED");
            try {
                create(userId, threeCardBody())
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.code").value("error.spread.content_unavailable"));
            } finally {
                setFixtureContentVersionStatus("ACTIVE");
            }

            assertNothingStoredNorCharged(userId);
        }

        @Test
        void stillReplaysAnExistingReadingWhenContentWentAwayAfterDrawing() throws Exception {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            String first = bodyOf(create(userId, key, threeCardBody()).andExpect(status().isCreated()));
            setFixtureContentVersionStatus("RETIRED");
            try {
                String second = bodyOf(create(userId, key, threeCardBody()).andExpect(status().isOk()));
                assertThat(second).isEqualTo(first);
            } finally {
                setFixtureContentVersionStatus("ACTIVE");
            }
        }

        @Test
        void refusesWithoutDrawingWhenTheReversalModeIsOpposite() throws Exception {
            UUID userId = createUser("OPPOSITE");

            create(userId, threeCardBody())
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.spread.reversal_mode_unsupported"));

            assertNothingStoredNorCharged(userId);
        }
    }

    @Nested
    class WhenTheWalletCrossesACycleBoundary {

        private ResultActions spend(UUID userId) throws Exception {
            return create(userId, validBody("ONE_CARD", 1));
        }

        @Test
        void keepsTheOldBalanceInsideTheFirstCycleAndGrantsNothingEarly() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(1)));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(40));

            clock.freezeAt(noonOf(day(7)));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(30));

            assertThat(countLedger(userId, "GRANT")).isEqualTo(1);
            assertThat(countLedger(userId, "EXPIRE")).isZero();
        }

        @Test
        void expiresTheOldFreeTokensAndGrantsAgainOnDayEightAfterActivityOnDaySeven() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(1)));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(40));
            recordActivity(userId, day(7));

            clock.freezeAt(noonOf(day(8)));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(40));

            assertThat(ledgerOf(userId))
                    .extracting(LedgerRow::type, LedgerRow::amount, LedgerRow::cycleNo)
                    .containsExactly(
                            tuple("GRANT", 50L, 1),
                            tuple("DEBIT", -10L, 1),
                            tuple("EXPIRE", -40L, 1),
                            tuple("GRANT", 50L, 2),
                            tuple("DEBIT", -10L, 2));
            assertThat(cycleNoOf(userId)).isEqualTo(2);
        }

        @Test
        void grantsNothingOnDayFifteenWhenTheLastActivityWasMoreThanSevenDaysBefore() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(1)));
            spend(userId).andExpect(status().isCreated());
            recordActivity(userId, day(7));

            clock.freezeAt(noonOf(day(15)));
            spend(userId)
                    .andExpect(status().isPaymentRequired())
                    .andExpect(jsonPath("$.code").value(INSUFFICIENT));

            assertThat(readingCount(userId)).isEqualTo(1);
            assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        }

        @Test
        void grantsAgainOnDayFifteenWhenTheUserWasActiveOnDayFourteen() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(1)));
            spend(userId).andExpect(status().isCreated());
            recordActivity(userId, day(14));

            clock.freezeAt(noonOf(day(15)));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(40));

            assertThat(cycleNoOf(userId)).isEqualTo(3);
            assertThat(countLedger(userId, "GRANT")).isEqualTo(2);
        }

        @Test
        void switchesCycleExactlyAtMidnightInVietnamTime() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            recordActivity(userId, day(7));
            clock.freezeAt(noonOf(day(1)));
            spend(userId).andExpect(status().isCreated());

            clock.freezeAt(Instant.parse("2026-11-07T16:59:59.999Z"));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(30));
            assertThat(cycleNoOf(userId)).isEqualTo(1);

            clock.freezeAt(Instant.parse("2026-11-07T17:00:00Z"));
            spend(userId).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(40));
            assertThat(cycleNoOf(userId)).isEqualTo(2);
        }
    }

    @Nested
    class WhatTheServerKeepsOutOfLogsAndAudit {

        private static final String MARKER = "SECRETQUESTIONMARKER98127";

        @Test
        void keepsTheQuestionOutOfEveryLogLineAndOutOfTheAuditTrail() throws Exception {
            Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
            Logger application = (Logger) LoggerFactory.getLogger("vn.t3tarot");
            Level previousLevel = application.getLevel();
            ListAppender<ILoggingEvent> appender = new ListAppender<>();
            appender.setContext(root.getLoggerContext());
            appender.start();
            root.addAppender(appender);
            application.setLevel(Level.DEBUG);
            UUID userId = createUser();
            String question = "Is it " + MARKER + " going to happen?";
            Map<String, Object> body = with(threeCardBody(), "question", question);
            try {
                UUID key = UUID.randomUUID();
                create(userId, key, body).andExpect(status().isCreated());
                create(userId, key, body).andExpect(status().isOk());
                create(userId, with(body, "picked", List.of(1, 1, 2))).andExpect(status().isBadRequest());
                create(userId, with(body, "question", MARKER + " ".repeat(2) + "x".repeat(600)))
                        .andExpect(status().isBadRequest());
                create(userId, with(body, "questionLimit", 9)).andExpect(status().isBadRequest());
                setBalances(userId, 0, 0);
                create(userId, body).andExpect(status().isPaymentRequired());
            } finally {
                root.detachAppender(appender);
                application.setLevel(previousLevel);
            }

            List<String> lines = new ArrayList<>();
            for (ILoggingEvent event : appender.list) {
                lines.add(event.getFormattedMessage());
                if (event.getThrowableProxy() != null) {
                    lines.add(ThrowableProxyUtil.asString(event.getThrowableProxy()));
                }
                lines.add(String.valueOf(event.getMDCPropertyMap()));
                lines.add(String.valueOf(event.getArgumentArray() == null ? "" : List.of(event.getArgumentArray())));
            }
            assertThat(appender.list).isNotEmpty();
            assertThat(lines).noneMatch(line -> line.contains(MARKER));
            assertThat(scalar(
                            Integer.class,
                            "SELECT count(*) FROM audit_log WHERE details::text LIKE ? OR entity_id LIKE ?"
                                    + " OR actor_id LIKE ?",
                            "%" + MARKER + "%",
                            "%" + MARKER + "%",
                            "%" + MARKER + "%"))
                    .isZero();
            assertThat(scalar(
                            Integer.class,
                            "SELECT count(*) FROM credit_ledger WHERE CAST(price_version AS text) LIKE ?",
                            "%" + MARKER + "%"))
                    .isZero();
            assertThat(scalar(
                            Integer.class,
                            "SELECT count(*) FROM reading_content rc JOIN reading r ON r.id = rc.reading_id"
                                    + " WHERE r.user_id = ? AND rc.question_text LIKE ?",
                            userId,
                            "%" + MARKER + "%"))
                    .isEqualTo(1);
        }

        @Test
        void doesNotPutTheQuestionInAnyErrorBody() throws Exception {
            UUID userId = createUser();
            Map<String, Object> body = with(threeCardBody(), "question", MARKER);
            fundWallet(userId, 0, 0);

            String paymentBody = bodyOf(create(userId, body).andExpect(status().isPaymentRequired()));
            String pickedBody =
                    bodyOf(create(userId, with(body, "picked", List.of(1, 1, 2))).andExpect(status().isBadRequest()));

            assertThat(paymentBody).doesNotContain(MARKER);
            assertThat(pickedBody).doesNotContain(MARKER);
        }
    }
}
