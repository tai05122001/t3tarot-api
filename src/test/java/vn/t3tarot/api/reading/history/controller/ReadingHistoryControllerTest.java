package vn.t3tarot.api.reading.history.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.security.TestJwtFactory;
import vn.t3tarot.api.reading.ReadingFixtures;

class ReadingHistoryControllerTest extends ApiIntegrationTest {

    private static final String PATH = "/readings";
    private static final Instant NOON_NOV_21_VN = Instant.parse("2026-11-21T05:00:00Z");
    private static final Instant LAST_MILLI_NOV_21_VN = Instant.parse("2026-11-21T16:59:59.999Z");
    private static final Instant FIRST_MILLI_NOV_22_VN = Instant.parse("2026-11-21T17:00:00Z");
    private static final Instant IN_A_WEEK = NOON_NOV_21_VN.plus(Duration.ofDays(7));
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 21);
    private static final String NOT_AUTHENTICATED = "error.auth.unauthenticated";
    private static final String NOT_FOUND = "error.resource.not_found";
    private static final String FORBIDDEN = "error.auth.forbidden";
    private static final String CARD_TEXTS = """
            [{"position":"PAST","text":"text of the first card","source":"LLM"},
             {"position":"PRESENT","text":"text of the second card","source":"KB_FALLBACK"}]
            """;
    private static final String ADVICE = "[\"first advice\",\"second advice\"]";

    private ReadingFixtures fixtures;

    @BeforeEach
    void provideContentAndFixtures() {
        clock.freezeAt(NOON_NOV_21_VN);
        fixtures = new ReadingFixtures(jdbcClient, ensureActiveContent());
    }

    private ResultActions list(UUID userId, String... queryParams) throws Exception {
        MockHttpServletRequestBuilder request = get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId));
        for (int index = 0; index < queryParams.length; index += 2) {
            request.param(queryParams[index], queryParams[index + 1]);
        }
        return mockMvc.perform(request);
    }

    private ResultActions view(UUID userId, Object readingId) throws Exception {
        return mockMvc.perform(get(PATH + "/" + readingId).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private String codeOf(int cardId) {
        return scalar(String.class, "SELECT code FROM card WHERE id = ?", cardId);
    }

    @Nested
    class ListingTheHistory {

        @Test
        void returnsAnEmptyPageWhenTheUserHasNoReading() throws Exception {
            list(createUser())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(0))
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(20))
                    .andExpect(jsonPath("$.totalItems").value(0))
                    .andExpect(jsonPath("$.totalPages").value(0))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        void listsOnlyReadingsOfTheCallerNewestFirst() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            UUID oldest = fixtures.daily(userA, TODAY.minusDays(2), NOON_NOV_21_VN.minus(Duration.ofDays(2)), IN_A_WEEK, 0, false);
            UUID newest = fixtures.daily(userA, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 16, true);
            UUID middle = fixtures.spread(
                    userA, NOON_NOV_21_VN.minus(Duration.ofDays(1)), IN_A_WEEK, "THREE_CARD", "LOVE", "ONE_MONTH",
                    "COMPLETED", List.of(1, 2, 3));
            UUID foreign = fixtures.daily(userB, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 5, false);

            String body = bodyOf(list(userA).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3)));

            List<String> ids = JsonPath.read(body, "$.items[*].readingId");
            assertThat(ids).containsExactly(newest.toString(), middle.toString(), oldest.toString());
            assertThat(body).doesNotContain(foreign.toString());
        }

        @Test
        void returnsMetadataAndCardsOfADailyReading() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 16, true);

            list(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].readingId").value(readingId.toString()))
                    .andExpect(jsonPath("$.items[0].kind").value("DAILY"))
                    .andExpect(jsonPath("$.items[0].spreadType").value("ONE_CARD"))
                    .andExpect(jsonPath("$.items[0].topic").value("GENERAL"))
                    .andExpect(jsonPath("$.items[0].timeFrame").doesNotExist())
                    .andExpect(jsonPath("$.items[0].drawDate").value("2026-11-21"))
                    .andExpect(jsonPath("$.items[0].status").value("DRAWN"))
                    .andExpect(jsonPath("$.items[0].createdAt").value("2026-11-21T05:00:00Z"))
                    .andExpect(jsonPath("$.items[0].isContentPurged").value(false))
                    .andExpect(jsonPath("$.items[0].cards.length()").value(1))
                    .andExpect(jsonPath("$.items[0].cards[0].position").value("DAILY"))
                    .andExpect(jsonPath("$.items[0].cards[0].id").value(16))
                    .andExpect(jsonPath("$.items[0].cards[0].code").value(codeOf(16)))
                    .andExpect(jsonPath("$.items[0].cards[0].isReversed").value(true));
        }

        @Test
        void returnsMetadataAndOrderedCardsOfASpread() throws Exception {
            UUID userId = createUser();
            fixtures.spread(
                    userId, NOON_NOV_21_VN, IN_A_WEEK, "FIVE_CARD", "CAREER", "SIX_MONTHS", "COMPLETED",
                    List.of(40, 7, 77, 0, 22));

            String body = bodyOf(list(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].kind").value("SPREAD"))
                    .andExpect(jsonPath("$.items[0].spreadType").value("FIVE_CARD"))
                    .andExpect(jsonPath("$.items[0].topic").value("CAREER"))
                    .andExpect(jsonPath("$.items[0].timeFrame").value("SIX_MONTHS"))
                    .andExpect(jsonPath("$.items[0].drawDate").doesNotExist())
                    .andExpect(jsonPath("$.items[0].status").value("COMPLETED")));

            assertThat((List<String>) JsonPath.read(body, "$.items[0].cards[*].position"))
                    .containsExactly("PAST", "PRESENT", "NEAR_FUTURE", "ADVICE", "OUTCOME");
            assertThat((List<Integer>) JsonPath.read(body, "$.items[0].cards[*].id"))
                    .containsExactly(40, 7, 77, 0, 22);
            assertThat((List<String>) JsonPath.read(body, "$.items[0].cards[*].code"))
                    .containsExactly(codeOf(40), codeOf(7), codeOf(77), codeOf(0), codeOf(22));
        }

        @Test
        void returnsNoCardsForAReadingWhoseCardsWereNotDrawnYet() throws Exception {
            UUID userId = createUser();
            fixtures.spreadWithoutCards(userId, NOON_NOV_21_VN, IN_A_WEEK);

            list(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].status").value("CREATED"))
                    .andExpect(jsonPath("$.items[0].cards.length()").value(0));
        }

        @Test
        void keepsEachReadingWithItsOwnCardsOnAMixedPage() throws Exception {
            UUID userId = createUser();
            fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);
            fixtures.spread(
                    userId, NOON_NOV_21_VN.minusSeconds(60), IN_A_WEEK, "THREE_CARD", "SELF", "ONE_WEEK", "DRAWN",
                    List.of(10, 11, 12));
            fixtures.spreadWithoutCards(userId, NOON_NOV_21_VN.minusSeconds(120), IN_A_WEEK);

            String body = bodyOf(list(userId).andExpect(status().isOk()));

            assertThat((List<Integer>) JsonPath.read(body, "$.items[0].cards[*].id")).containsExactly(3);
            assertThat((List<Integer>) JsonPath.read(body, "$.items[1].cards[*].id")).containsExactly(10, 11, 12);
            assertThat((List<Integer>) JsonPath.read(body, "$.items[2].cards[*].id")).isEmpty();
        }

        @Test
        void ordersByIdDescendingWhenCreationTimesTie() throws Exception {
            UUID userId = createUser();
            UUID first = fixtures.daily(userId, TODAY.minusDays(1), NOON_NOV_21_VN, IN_A_WEEK, 1, false);
            UUID second = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 2, false);

            String body = bodyOf(list(userId).andExpect(status().isOk()));

            List<String> expected = List.of(first, second).stream()
                    .sorted(Comparator.comparing(UUID::toString).reversed())
                    .map(UUID::toString)
                    .toList();
            assertThat((List<String>) JsonPath.read(body, "$.items[*].readingId")).containsExactlyElementsOf(expected);
        }

        @Test
        void neverExposesTheQuestionOrTheInterpretation() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);
            fixtures.content(readingId, "secret question text", CARD_TEXTS, "secret overview text", ADVICE);

            String body = bodyOf(list(userId).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].content").doesNotExist()));

            assertThat(body)
                    .doesNotContain("secret question text")
                    .doesNotContain("secret overview text")
                    .doesNotContain("text of the first card")
                    .doesNotContain("first advice");
        }

        @Test
        void exposesOnlyTheDocumentedFields() throws Exception {
            UUID userId = createUser();
            fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            list(userId)
                    .andExpect(jsonPath("$.length()").value(6))
                    .andExpect(jsonPath("$.items[0].length()").value(10))
                    .andExpect(jsonPath("$.items[0].cards[0].length()").value(4))
                    .andExpect(jsonPath("$.items[0].userId").doesNotExist())
                    .andExpect(jsonPath("$.items[0].reversalMode").doesNotExist())
                    .andExpect(jsonPath("$.items[0].deckId").doesNotExist());
        }

        @Test
        void ignoresAUserIdSentByTheClient() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            fixtures.daily(userB, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            list(userA, "userId", userB.toString())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(0));
        }
    }

    @Nested
    class Paginating {

        private UUID userWithReadings(int count) {
            UUID userId = createUser();
            for (int index = 0; index < count; index++) {
                fixtures.daily(userId, TODAY.minusDays(index), NOON_NOV_21_VN.minus(Duration.ofDays(index)), IN_A_WEEK, index % 78, false);
            }
            return userId;
        }

        @Test
        void usesPageZeroAndSizeTwentyByDefault() throws Exception {
            UUID userId = userWithReadings(25);

            list(userId)
                    .andExpect(jsonPath("$.items.length()").value(20))
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(20))
                    .andExpect(jsonPath("$.totalItems").value(25))
                    .andExpect(jsonPath("$.totalPages").value(2))
                    .andExpect(jsonPath("$.hasNext").value(true));
        }

        @Test
        void walksEveryPageWithoutGapOrRepeat() throws Exception {
            UUID userId = userWithReadings(25);

            String first = bodyOf(list(userId, "page", "0", "size", "10")
                    .andExpect(jsonPath("$.items.length()").value(10))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.hasNext").value(true)));
            String second = bodyOf(list(userId, "page", "1", "size", "10")
                    .andExpect(jsonPath("$.items.length()").value(10))
                    .andExpect(jsonPath("$.hasNext").value(true)));
            String third = bodyOf(list(userId, "page", "2", "size", "10")
                    .andExpect(jsonPath("$.items.length()").value(5))
                    .andExpect(jsonPath("$.hasNext").value(false)));

            List<String> all = new ArrayList<>();
            all.addAll(JsonPath.read(first, "$.items[*].readingId"));
            all.addAll(JsonPath.read(second, "$.items[*].readingId"));
            all.addAll(JsonPath.read(third, "$.items[*].readingId"));
            assertThat(all).hasSize(25).doesNotHaveDuplicates();
            assertThat((List<String>) JsonPath.read(first, "$.items[*].drawDate")).first().isEqualTo("2026-11-21");
            assertThat((List<String>) JsonPath.read(third, "$.items[*].drawDate")).last().isEqualTo("2026-10-28");
        }

        @Test
        void returnsAnEmptyPageBeyondTheLastOne() throws Exception {
            UUID userId = userWithReadings(3);

            list(userId, "page", "5", "size", "10")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(0))
                    .andExpect(jsonPath("$.page").value(5))
                    .andExpect(jsonPath("$.totalItems").value(3))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        void acceptsTheLargestAllowedPageSize() throws Exception {
            UUID userId = userWithReadings(51);

            String body = bodyOf(list(userId, "size", "50")
                    .andExpect(jsonPath("$.items.length()").value(50))
                    .andExpect(jsonPath("$.hasNext").value(true)));

            assertThat((List<String>) JsonPath.read(body, "$.items[*].cards[0].code")).hasSize(50).doesNotContainNull();
        }

        @ParameterizedTest
        @CsvSource({"page, -1", "size, 0", "size, 51", "size, -5"})
        void rejectsAPageOrSizeOutOfRange(String name, String value) throws Exception {
            list(createUser(), name, value)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors[0].field").value(name))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.out_of_range"));
        }

        @ParameterizedTest
        @CsvSource({"page, abc", "size, 1.5", "size, 10x"})
        void rejectsAPageOrSizeThatIsNotAWholeNumber(String name, String value) throws Exception {
            list(createUser(), name, value)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors[0].field").value(name));
        }
    }

    @Nested
    class RetentionOfContent {

        @Test
        void flagsAPurgedReadingAndAnExpiredOneButNotARetainedOne() throws Exception {
            UUID userId = createUser();
            UUID retained = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 1, false);
            UUID purged = fixtures.daily(
                    userId, TODAY.minusDays(1), NOON_NOV_21_VN.minusSeconds(60), IN_A_WEEK, 2, false);
            fixtures.markPurged(purged, NOON_NOV_21_VN.minusSeconds(30));
            UUID expired = fixtures.daily(
                    userId, TODAY.minusDays(2), NOON_NOV_21_VN.minusSeconds(120), NOON_NOV_21_VN.minusSeconds(1), 3, false);

            String body = bodyOf(list(userId).andExpect(status().isOk()));

            assertThat((List<Boolean>) JsonPath.read(body, "$.items[?(@.readingId == '" + retained + "')].isContentPurged"))
                    .containsExactly(false);
            assertThat((List<Boolean>) JsonPath.read(body, "$.items[?(@.readingId == '" + purged + "')].isContentPurged"))
                    .containsExactly(true);
            assertThat((List<Boolean>) JsonPath.read(body, "$.items[?(@.readingId == '" + expired + "')].isContentPurged"))
                    .containsExactly(true);
        }

        @Test
        void keepsCardsOfAPurgedReading() throws Exception {
            UUID userId = createUser();
            UUID purged = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 9, true);
            fixtures.markPurged(purged, NOON_NOV_21_VN);

            list(userId)
                    .andExpect(jsonPath("$.items[0].isContentPurged").value(true))
                    .andExpect(jsonPath("$.items[0].cards[0].id").value(9))
                    .andExpect(jsonPath("$.items[0].cards[0].isReversed").value(true));
        }

        @Test
        void expiresContentExactlyAtQuestionExpiresAt() throws Exception {
            UUID userId = createUser();
            Instant expiresAt = NOON_NOV_21_VN.plusSeconds(60);
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, expiresAt, 4, false);
            fixtures.content(readingId, "question", CARD_TEXTS, "overview", ADVICE);

            clock.freezeAt(expiresAt.minusMillis(1));
            view(userId, readingId)
                    .andExpect(jsonPath("$.isContentPurged").value(false))
                    .andExpect(jsonPath("$.content.question").value("question"));

            clock.freezeAt(expiresAt);
            view(userId, readingId)
                    .andExpect(jsonPath("$.isContentPurged").value(true))
                    .andExpect(jsonPath("$.content").doesNotExist());
        }
    }

    @Nested
    class ViewingOneReading {

        @Test
        void returnsAFreshlyDrawnDailyCardWithoutContent() throws Exception {
            UUID userId = createUser();
            String drawn = bodyOf(mockMvc.perform(post("/readings/daily")
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                    .andExpect(status().isCreated()));
            String readingId = JsonPath.read(drawn, "$.readingId");

            view(userId, readingId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.readingId").value(readingId))
                    .andExpect(jsonPath("$.kind").value("DAILY"))
                    .andExpect(jsonPath("$.spreadType").value("ONE_CARD"))
                    .andExpect(jsonPath("$.topic").value("GENERAL"))
                    .andExpect(jsonPath("$.drawDate").value("2026-11-21"))
                    .andExpect(jsonPath("$.status").value("DRAWN"))
                    .andExpect(jsonPath("$.createdAt").value("2026-11-21T05:00:00Z"))
                    .andExpect(jsonPath("$.questionExpiresAt").value("2026-11-28T05:00:00Z"))
                    .andExpect(jsonPath("$.isContentPurged").value(false))
                    .andExpect(jsonPath("$.cards.length()").value(1))
                    .andExpect(jsonPath("$.cards[0].position").value("DAILY"))
                    .andExpect(jsonPath("$.cards[0].id").value((Integer) JsonPath.read(drawn, "$.card.id")))
                    .andExpect(jsonPath("$.cards[0].code").value((String) JsonPath.read(drawn, "$.card.code")))
                    .andExpect(jsonPath("$.cards[0].isReversed").value((Boolean) JsonPath.read(drawn, "$.card.isReversed")))
                    .andExpect(jsonPath("$.content").doesNotExist());
        }

        @Test
        void showsTheSameDailyCardOnTheNextDayWithoutDrawingAgain() throws Exception {
            UUID userId = createUser();
            clock.freezeAt(LAST_MILLI_NOV_21_VN);
            String drawn = bodyOf(mockMvc.perform(post("/readings/daily")
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                    .andExpect(status().isCreated()));
            String readingId = JsonPath.read(drawn, "$.readingId");

            clock.freezeAt(FIRST_MILLI_NOV_22_VN);

            view(userId, readingId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.drawDate").value("2026-11-21"))
                    .andExpect(jsonPath("$.cards[0].id").value((Integer) JsonPath.read(drawn, "$.card.id")));
            assertThat(scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId)).isEqualTo(1);
            assertThat(scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", userId.toString()))
                    .isEqualTo(1);
        }

        @Test
        void returnsTheQuestionAndTheStoredInterpretation() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.spread(
                    userId, NOON_NOV_21_VN, IN_A_WEEK, "THREE_CARD", "LOVE", "THREE_MONTHS", "COMPLETED",
                    List.of(2, 18, 50));
            fixtures.content(readingId, "a question", CARD_TEXTS, "an overview", ADVICE);

            view(userId, readingId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.kind").value("SPREAD"))
                    .andExpect(jsonPath("$.timeFrame").value("THREE_MONTHS"))
                    .andExpect(jsonPath("$.drawDate").doesNotExist())
                    .andExpect(jsonPath("$.cards.length()").value(3))
                    .andExpect(jsonPath("$.content.question").value("a question"))
                    .andExpect(jsonPath("$.content.overview").value("an overview"))
                    .andExpect(jsonPath("$.content.advice[0]").value("first advice"))
                    .andExpect(jsonPath("$.content.advice[1]").value("second advice"))
                    .andExpect(jsonPath("$.content.cardTexts.length()").value(2))
                    .andExpect(jsonPath("$.content.cardTexts[0].position").value("PAST"))
                    .andExpect(jsonPath("$.content.cardTexts[0].text").value("text of the first card"))
                    .andExpect(jsonPath("$.content.cardTexts[0].source").value("LLM"))
                    .andExpect(jsonPath("$.content.cardTexts[1].source").value("KB_FALLBACK"));
        }

        @Test
        void returnsEmptyListsWhenOnlyTheQuestionIsStored() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.spread(
                    userId, NOON_NOV_21_VN, IN_A_WEEK, "THREE_CARD", "SELF", "ONE_WEEK", "DRAWN", List.of(5, 6, 7));
            fixtures.content(readingId, "only a question", null, null, null);

            view(userId, readingId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.question").value("only a question"))
                    .andExpect(jsonPath("$.content.cardTexts.length()").value(0))
                    .andExpect(jsonPath("$.content.overview").doesNotExist())
                    .andExpect(jsonPath("$.content.advice.length()").value(0));
        }

        @Test
        void hidesContentOfAPurgedReadingButKeepsTheCards() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 12, false);
            fixtures.content(readingId, "purged question", CARD_TEXTS, "purged overview", ADVICE);
            fixtures.markPurged(readingId, NOON_NOV_21_VN);

            String body = bodyOf(view(userId, readingId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isContentPurged").value(true))
                    .andExpect(jsonPath("$.content").doesNotExist())
                    .andExpect(jsonPath("$.cards[0].id").value(12)));

            assertThat(body).doesNotContain("purged question").doesNotContain("purged overview");
        }

        @Test
        void returnsNoCardsForAReadingWhoseCardsWereNotDrawnYet() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.spreadWithoutCards(userId, NOON_NOV_21_VN, IN_A_WEEK);

            view(userId, readingId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CREATED"))
                    .andExpect(jsonPath("$.cards.length()").value(0));
        }

        @Test
        void exposesOnlyTheDocumentedFields() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            view(userId, readingId)
                    .andExpect(jsonPath("$.length()").value(12))
                    .andExpect(jsonPath("$.userId").doesNotExist())
                    .andExpect(jsonPath("$.reversalMode").doesNotExist())
                    .andExpect(jsonPath("$.deckId").doesNotExist())
                    .andExpect(jsonPath("$.followupCount").doesNotExist());
        }

        @Test
        void answersWithoutCallingAnythingThatWritesAudit() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            view(userId, readingId).andExpect(status().isOk());
            list(userId).andExpect(status().isOk());

            assertThat(scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", userId.toString()))
                    .isZero();
        }
    }

    @Nested
    class WhenReadingBelongsToSomeoneElse {

        @Test
        void answersNotFoundForAReadingOfAnotherUser() throws Exception {
            UUID owner = createUser();
            UUID intruder = createUser();
            UUID readingId = fixtures.daily(owner, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);
            fixtures.content(readingId, "private question", CARD_TEXTS, "private overview", ADVICE);

            String body = bodyOf(view(intruder, readingId)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(NOT_FOUND)));

            assertThat(body).doesNotContain("private question").doesNotContain("private overview");
        }

        @Test
        void answersTheSameForAnUnknownReadingSoExistenceIsNotRevealed() throws Exception {
            UUID owner = createUser();
            UUID intruder = createUser();
            UUID existing = fixtures.daily(owner, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            String foreign = bodyOf(view(intruder, existing).andExpect(status().isNotFound()));
            String unknown = bodyOf(view(intruder, UUID.randomUUID()).andExpect(status().isNotFound()));

            assertThat(JsonPath.<String>read(foreign, "$.code")).isEqualTo(JsonPath.<String>read(unknown, "$.code"));
            assertThat(JsonPath.<Integer>read(foreign, "$.status")).isEqualTo(JsonPath.<Integer>read(unknown, "$.status"));
        }

        @Test
        void stillServesTheReadingToItsOwner() throws Exception {
            UUID owner = createUser();
            UUID intruder = createUser();
            UUID readingId = fixtures.daily(owner, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            view(intruder, readingId).andExpect(status().isNotFound());
            view(owner, readingId).andExpect(status().isOk());
        }
    }

    @Nested
    class WhenPathIsNotAReadingId {

        @ParameterizedTest
        @ValueSource(strings = {"abc", "12345", "0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5", "0192f3a4-7b2c-7d10-9a3e-5c1d2e3f4a5bb"})
        void answersNotFoundForAPathSegmentThatIsNotAUuid(String segment) throws Exception {
            view(createUser(), segment)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(NOT_FOUND));
        }

        @Test
        void keepsTheDailyPathReservedForDrawing() throws Exception {
            mockMvc.perform(get(PATH + "/daily").header(HttpHeaders.AUTHORIZATION, bearerFor(createUser())))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("error.http.method_not_allowed"));
        }

        @Test
        void rejectsPostOnTheCollection() throws Exception {
            mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(createUser())))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("error.http.method_not_allowed"));
        }
    }

    @Nested
    class WhenContentIsMalformed {

        @Test
        void answersInternalErrorWithoutLeakingTheStoredText() throws Exception {
            UUID userId = createUser();
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);
            fixtures.content(readingId, "q", "[{\"position\":\"NOT_A_POSITION\",\"text\":\"leaky text\",\"source\":\"LLM\"}]", null, null);

            String body = bodyOf(view(userId, readingId)
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("error.server.internal")));

            assertThat(body).doesNotContain("leaky text").doesNotContain("NOT_A_POSITION");
        }
    }

    @Nested
    class WhenAccessTokenIsNotValid {

        @Test
        void rejectsRequestsWithoutToken() throws Exception {
            mockMvc.perform(get(PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
            mockMvc.perform(get(PATH + "/" + UUID.randomUUID()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void rejectsAnExpiredToken() throws Exception {
            UUID userId = createUser();
            fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);
            TestJwtFactory.Claims expired = TestJwtFactory.validClaims()
                    .withSubject(userId.toString())
                    .withLifetime(Duration.ofMinutes(-5));

            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerWith(expired)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void rejectsATokenSignedByAnotherKey() throws Exception {
            UUID userId = createUser();
            String forged = TestJwtFactory.untrustedToken(
                    TestJwtFactory.validClaims().withSubject(userId.toString()));

            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void rejectsATokenWhoseSubjectIsNotAUserId() throws Exception {
            String token = bearerWith(TestJwtFactory.validClaims().withSubject("not-a-uuid"));

            mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }
    }

    @Nested
    class WhenAccountIsNotActive {

        @ParameterizedTest
        @ValueSource(strings = {"LOCKED", "DELETED"})
        void refusesBothEndpointsForAnAccountThatIsNotActive(String accountStatus) throws Exception {
            UUID userId = createUser("BLOCKED", 7, accountStatus);
            UUID readingId = fixtures.daily(userId, TODAY, NOON_NOV_21_VN, IN_A_WEEK, 3, false);

            list(userId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
            view(userId, readingId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void refusesATokenOfAUserThatDoesNotExist() throws Exception {
            list(UUID.randomUUID()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }
    }
}
