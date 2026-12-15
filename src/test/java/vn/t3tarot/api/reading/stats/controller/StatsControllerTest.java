package vn.t3tarot.api.reading.stats.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.reading.ReadingFixtures;

class StatsControllerTest extends ApiIntegrationTest {

    private static final String PATH = "/users/me/stats";
    private static final Instant NOON_DEC_14_VN = Instant.parse("2026-12-14T05:00:00Z");
    private static final Instant IN_A_WEEK = NOON_DEC_14_VN.plus(Duration.ofDays(7));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final Instant LAST_SECOND_DEC_14_VN = Instant.parse("2026-12-14T16:59:59Z");
    private static final Instant FIRST_SECOND_DEC_15_VN = Instant.parse("2026-12-14T17:00:00Z");

    private ReadingFixtures fixtures;

    @BeforeEach
    void provideFixtures() {
        clock.freezeAt(NOON_DEC_14_VN);
        fixtures = new ReadingFixtures(jdbcClient, ensureActiveContent());
    }

    private ResultActions stats(UUID userId) throws Exception {
        return mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)));
    }

    private void dailyOn(UUID userId, LocalDate drawDate) {
        fixtures.daily(userId, drawDate, drawDate.atStartOfDay().toInstant(ZoneOffset.UTC), IN_A_WEEK, 0, false);
    }

    private void spread(UUID userId, String topic, String status, int... cardIds) {
        fixtures.spread(
                userId, NOON_DEC_14_VN, IN_A_WEEK, "THREE_CARD", topic, "ONE_MONTH", status,
                Arrays.stream(cardIds).boxed().toList());
    }

    private void registeredAt(UUID userId, String instant) {
        jdbcClient.sql("UPDATE app_user SET created_at = CAST(:at AS timestamptz) WHERE id = :id")
                .param("at", instant)
                .param("id", userId)
                .update();
    }

    @Nested
    class Access {

        @Test
        void answersUnauthorizedWithoutAToken() throws Exception {
            mockMvc.perform(get(PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("error.auth.unauthenticated"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"LOCKED", "DELETED"})
        void answersForbiddenForAnAccountThatIsNotActive(String accountStatus) throws Exception {
            stats(createUser("BLOCKED", 7, accountStatus))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.auth.forbidden"));
        }

        @Test
        void answersForbiddenForATokenOfAnUnknownUser() throws Exception {
            stats(UUID.randomUUID())
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("error.auth.forbidden"));
        }
    }

    @Nested
    class Figures {

        @Test
        void returnsZerosAndEmptyListsForAnAccountWithoutReadings() throws Exception {
            stats(createUser())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.readingCount").value(0))
                    .andExpect(jsonPath("$.streakDays").value(0))
                    .andExpect(jsonPath("$.followupCount").value(0))
                    .andExpect(jsonPath("$.memberDays").value(0))
                    .andExpect(jsonPath("$.topics.length()").value(0))
                    .andExpect(jsonPath("$.topCards.length()").value(0));
        }

        @Test
        void returnsEveryFigureForAnActiveUser() throws Exception {
            UUID userId = createUser();
            registeredAt(userId, "2026-11-14T05:00:00Z");
            dailyOn(userId, TODAY);
            dailyOn(userId, TODAY.minusDays(1));
            spread(userId, "LOVE", "COMPLETED", 1, 2, 3);
            spread(userId, "LOVE", "FAILED", 1, 4, 5);
            spread(userId, "SELF", "DRAWN", 6, 7, 8);
            spread(userId, "CAREER", "CREATED", 9, 10, 11);
            jdbcClient.sql("UPDATE reading SET followup_count = 2 WHERE user_id = :userId AND status = 'COMPLETED'")
                    .param("userId", userId)
                    .update();

            stats(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.readingCount").value(6))
                    .andExpect(jsonPath("$.streakDays").value(2))
                    .andExpect(jsonPath("$.followupCount").value(2))
                    .andExpect(jsonPath("$.memberDays").value(30))
                    .andExpect(jsonPath("$.topics.length()").value(3))
                    .andExpect(jsonPath("$.topics[0].topic").value("LOVE"))
                    .andExpect(jsonPath("$.topics[0].percent").value(50))
                    .andExpect(jsonPath("$.topics[1].topic").value("CAREER"))
                    .andExpect(jsonPath("$.topics[1].percent").value(25))
                    .andExpect(jsonPath("$.topics[2].topic").value("SELF"))
                    .andExpect(jsonPath("$.topics[2].percent").value(25))
                    .andExpect(jsonPath("$.topCards.length()").value(3))
                    .andExpect(jsonPath("$.topCards[0].cardCode").value("THE_FOOL"))
                    .andExpect(jsonPath("$.topCards[0].count").value(2));
        }

        @Test
        void mergesTheTopicsBeyondTheThirdIntoOtherAndAddsUpToOneHundred() throws Exception {
            UUID userId = createUser();
            for (int index = 0; index < 3; index++) {
                spread(userId, "LOVE", "COMPLETED", 10 + index, 20 + index, 30 + index);
            }
            spread(userId, "CAREER", "COMPLETED", 1, 2, 3);
            spread(userId, "CAREER", "COMPLETED", 4, 5, 6);
            spread(userId, "FINANCE", "COMPLETED", 7, 8, 9);
            spread(userId, "SELF", "COMPLETED", 40, 41, 42);
            spread(userId, "GENERAL", "COMPLETED", 43, 44, 45);

            String body = stats(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.topics.length()").value(4))
                    .andExpect(jsonPath("$.topics[0].topic").value("LOVE"))
                    .andExpect(jsonPath("$.topics[1].topic").value("CAREER"))
                    .andExpect(jsonPath("$.topics[2].topic").value("FINANCE"))
                    .andExpect(jsonPath("$.topics[3].topic").value("OTHER"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            int total = JsonPath.<List<Integer>>read(body, "$.topics[*].percent").stream()
                    .mapToInt(Integer::intValue)
                    .sum();
            assertThat(total).isEqualTo(100);
        }

        @Test
        void leavesTheDailyCardOutOfTheTopics() throws Exception {
            UUID userId = createUser();
            dailyOn(userId, TODAY);
            dailyOn(userId, TODAY.minusDays(1));

            stats(userId).andExpect(status().isOk()).andExpect(jsonPath("$.topics.length()").value(0));
        }

        @Test
        void listsAtMostThreeTopCardsByCountThenCardId() throws Exception {
            UUID userId = createUser();
            spread(userId, "LOVE", "COMPLETED", 5, 9, 12);
            spread(userId, "LOVE", "COMPLETED", 9, 5, 14);
            spread(userId, "LOVE", "COMPLETED", 9, 13, 15);

            String code9 = scalar(String.class, "SELECT code FROM card WHERE id = 9");
            String code5 = scalar(String.class, "SELECT code FROM card WHERE id = 5");
            String code12 = scalar(String.class, "SELECT code FROM card WHERE id = 12");
            stats(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.topCards.length()").value(3))
                    .andExpect(jsonPath("$.topCards[0].cardCode").value(code9))
                    .andExpect(jsonPath("$.topCards[0].count").value(3))
                    .andExpect(jsonPath("$.topCards[1].cardCode").value(code5))
                    .andExpect(jsonPath("$.topCards[1].count").value(2))
                    .andExpect(jsonPath("$.topCards[2].cardCode").value(code12))
                    .andExpect(jsonPath("$.topCards[2].count").value(1));
        }

        @Test
        void neverMixesInTheDataOfAnotherUser() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            dailyOn(userA, TODAY);
            for (int day = 0; day < 5; day++) {
                dailyOn(userB, TODAY.minusDays(day));
            }
            spread(userB, "LOVE", "COMPLETED", 1, 2, 3);
            jdbcClient.sql("UPDATE reading SET followup_count = 3 WHERE user_id = :userId")
                    .param("userId", userB)
                    .update();
            registeredAt(userB, "2026-01-01T05:00:00Z");

            stats(userA)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.readingCount").value(1))
                    .andExpect(jsonPath("$.streakDays").value(1))
                    .andExpect(jsonPath("$.followupCount").value(0))
                    .andExpect(jsonPath("$.memberDays").value(0))
                    .andExpect(jsonPath("$.topics.length()").value(0))
                    .andExpect(jsonPath("$.topCards.length()").value(1));
        }

        @Test
        void reflectsANewReadingOnTheNextCallBecauseNothingIsCached() throws Exception {
            UUID userId = createUser();

            stats(userId).andExpect(jsonPath("$.readingCount").value(0));
            dailyOn(userId, TODAY);
            stats(userId).andExpect(jsonPath("$.readingCount").value(1)).andExpect(jsonPath("$.streakDays").value(1));
        }
    }

    @Nested
    class MemberDays {

        @Test
        void isZeroOnTheRegistrationDay() throws Exception {
            UUID userId = createUser();
            registeredAt(userId, "2026-12-14T00:30:00Z");

            stats(userId).andExpect(status().isOk()).andExpect(jsonPath("$.memberDays").value(0));
        }

        @Test
        void flipsToOneAtVietnameseMidnightNotAtUtcMidnight() throws Exception {
            UUID userId = createUser();
            registeredAt(userId, "2026-12-14T16:59:59Z");

            clock.freezeAt(LAST_SECOND_DEC_14_VN);
            stats(userId).andExpect(jsonPath("$.memberDays").value(0));
            clock.freezeAt(FIRST_SECOND_DEC_15_VN);
            stats(userId).andExpect(jsonPath("$.memberDays").value(1));
        }
    }

    @Nested
    class StreakAroundVietnameseMidnight {

        @Test
        void keepsYesterdaysStreakAtTheLastSecondOfTheDayWhenTodayIsNotDrawn() throws Exception {
            UUID userId = createUser();
            dailyOn(userId, TODAY.minusDays(1));
            dailyOn(userId, TODAY.minusDays(2));

            clock.freezeAt(LAST_SECOND_DEC_14_VN);
            stats(userId).andExpect(jsonPath("$.streakDays").value(2));
        }

        @Test
        void breaksTheStreakAtMidnightWhenTheDayBeforeYesterdayIsTheLastDrawn() throws Exception {
            UUID userId = createUser();
            dailyOn(userId, TODAY.minusDays(1));
            dailyOn(userId, TODAY.minusDays(2));

            clock.freezeAt(FIRST_SECOND_DEC_15_VN);
            stats(userId).andExpect(jsonPath("$.streakDays").value(0));
        }

        @Test
        void countsACardDrawnAfterMidnightVietnamAsTodayEvenThoughUtcStillSaysYesterday() throws Exception {
            UUID userId = createUser();
            dailyOn(userId, TODAY.plusDays(1));
            dailyOn(userId, TODAY);

            clock.freezeAt(FIRST_SECOND_DEC_15_VN);
            stats(userId).andExpect(jsonPath("$.streakDays").value(2));
        }

        @Test
        void startsFromYesterdayBeforeTodaysCardAndFromTodayAfterIt() throws Exception {
            UUID userId = createUser();
            dailyOn(userId, TODAY.minusDays(1));

            stats(userId).andExpect(jsonPath("$.streakDays").value(1));
            dailyOn(userId, TODAY);
            stats(userId).andExpect(jsonPath("$.streakDays").value(2));
        }
    }
}
