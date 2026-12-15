package vn.t3tarot.api.reading.stats.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.reading.ReadingFixtures;
import vn.t3tarot.api.reading.stats.entity.ReadingTotals;
import vn.t3tarot.api.reading.stats.entity.TopCard;
import vn.t3tarot.api.reading.stats.entity.TopicCount;

class StatsRepositoryTest extends ApiIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-14T05:00:00Z");
    private static final Instant IN_A_WEEK = NOW.plus(Duration.ofDays(7));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    @Autowired
    private StatsRepository repository;

    private ReadingFixtures fixtures;

    @BeforeEach
    void provideFixtures() {
        fixtures = new ReadingFixtures(jdbcClient, ensureActiveContent());
    }

    private void dailyOn(UUID userId, LocalDate drawDate) {
        fixtures.daily(userId, drawDate, NOW.minus(Duration.ofDays(TODAY.toEpochDay() - drawDate.toEpochDay())), IN_A_WEEK, 0, false);
    }

    private void daysAgo(UUID userId, int... days) {
        for (int day : days) {
            dailyOn(userId, TODAY.minusDays(day));
        }
    }

    private void spread(UUID userId, String topic, String status, int... cardIds) {
        String spreadType = cardIds.length == 5 ? "FIVE_CARD" : "THREE_CARD";
        fixtures.spread(userId, NOW, IN_A_WEEK, spreadType, topic, "ONE_MONTH", status,
                Arrays.stream(cardIds).boxed().toList());
    }

    @Nested
    class MemberSince {

        @Test
        void returnsTheCreationTimeOfAnActiveAccount() {
            UUID userId = createUser();
            jdbcClient.sql("UPDATE app_user SET created_at = CAST(:at AS timestamptz) WHERE id = :id")
                    .param("at", "2026-11-21T05:00:00Z")
                    .param("id", userId)
                    .update();

            assertThat(repository.findActiveMemberSince(userId)).contains(Instant.parse("2026-11-21T05:00:00Z"));
        }

        @Test
        void returnsNothingForAccountsThatAreNotActiveOrUnknown() {
            assertThat(repository.findActiveMemberSince(createUser("BLOCKED", 7, "LOCKED"))).isEmpty();
            assertThat(repository.findActiveMemberSince(createUser("BLOCKED", 7, "DELETED"))).isEmpty();
            assertThat(repository.findActiveMemberSince(UUID.randomUUID())).isEmpty();
        }
    }

    @Nested
    class Totals {

        @Test
        void returnsZerosWithoutReadings() {
            UUID userId = createUser();

            assertThat(repository.countReadings(userId)).isZero();
            assertThat(repository.findTotals(userId)).isEqualTo(new ReadingTotals(0, 0));
        }

        @Test
        void countsEveryStatusAndSumsTheFollowupsOfTheCallerOnly() {
            UUID userA = createUser();
            UUID userB = createUser();
            dailyOn(userA, TODAY);
            spread(userA, "LOVE", "COMPLETED", 1, 2, 3);
            spread(userA, "LOVE", "FAILED", 4, 5, 6);
            fixtures.spreadWithoutCards(userA, NOW, IN_A_WEEK);
            dailyOn(userB, TODAY);
            jdbcClient.sql("UPDATE reading SET followup_count = 2 WHERE user_id = :userId AND status = 'COMPLETED'")
                    .param("userId", userA)
                    .update();
            jdbcClient.sql("UPDATE reading SET followup_count = 1 WHERE user_id = :userId AND status = 'FAILED'")
                    .param("userId", userA)
                    .update();
            jdbcClient.sql("UPDATE reading SET followup_count = 3 WHERE user_id = :userId")
                    .param("userId", userB)
                    .update();

            assertThat(repository.countReadings(userA)).isEqualTo(4);
            assertThat(repository.findTotals(userA)).isEqualTo(new ReadingTotals(4, 3));
            assertThat(repository.findTotals(userB)).isEqualTo(new ReadingTotals(1, 3));
        }
    }

    @Nested
    class DailyStreak {

        @Test
        void isZeroWithoutAnyDailyCard() {
            assertThat(repository.countDailyStreak(createUser(), TODAY)).isZero();
        }

        @Test
        void countsOneWhenOnlyTodayIsDrawn() {
            UUID userId = createUser();
            daysAgo(userId, 0);

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(1);
        }

        @Test
        void countsBackwardsFromTodayWhenTodayIsDrawn() {
            UUID userId = createUser();
            daysAgo(userId, 0, 1, 2);

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(3);
        }

        @Test
        void countsBackwardsFromYesterdayWhenTodayIsNotDrawnYet() {
            UUID userId = createUser();
            daysAgo(userId, 1, 2, 3, 4);

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(4);
        }

        @Test
        void isZeroWhenYesterdayIsMissingToo() {
            UUID userId = createUser();
            daysAgo(userId, 2, 3, 4);

            assertThat(repository.countDailyStreak(userId, TODAY)).isZero();
        }

        @Test
        void stopsAtTheFirstGapAndIgnoresOlderRuns() {
            UUID userId = createUser();
            daysAgo(userId, 0, 1, 3, 4, 5, 6);

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(2);
        }

        @Test
        void ignoresAGapThatIsOlderThanYesterdayWhenTodayIsNotDrawn() {
            UUID userId = createUser();
            daysAgo(userId, 1, 3, 4);

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(1);
        }

        @Test
        void ignoresDrawDatesInTheFuture() {
            UUID userId = createUser();
            daysAgo(userId, 0, 1, -1, -2);

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(2);
        }

        @Test
        void keepsCountingAcrossAMonthAndYearBoundary() {
            UUID userId = createUser();
            LocalDate newYearsDay = LocalDate.of(2027, 1, 1);
            for (int day = 0; day < 5; day++) {
                dailyOn(userId, newYearsDay.minusDays(day));
            }

            assertThat(repository.countDailyStreak(userId, newYearsDay)).isEqualTo(5);
        }

        @Test
        void countsALongStreak() {
            UUID userId = createUser();
            for (int day = 0; day < 60; day++) {
                dailyOn(userId, TODAY.minusDays(day));
            }

            assertThat(repository.countDailyStreak(userId, TODAY)).isEqualTo(60);
        }

        @Test
        void doesNotCountSpreadReadingsOrDailyCardsOfOtherUsers() {
            UUID userA = createUser();
            UUID userB = createUser();
            daysAgo(userA, 0);
            spread(userA, "LOVE", "COMPLETED", 1, 2, 3);
            daysAgo(userB, 1, 2, 3, 4);

            assertThat(repository.countDailyStreak(userA, TODAY)).isEqualTo(1);
        }
    }

    @Nested
    class Topics {

        @Test
        void isEmptyWithoutSpreadsAndIgnoresTheDailyCard() {
            UUID userId = createUser();
            daysAgo(userId, 0, 1);

            assertThat(repository.countSpreadsByTopic(userId)).isEmpty();
        }

        @Test
        void countsSpreadsOfEveryStatusByCountDescendingThenTopicAscending() {
            UUID userId = createUser();
            spread(userId, "LOVE", "COMPLETED", 1, 2, 3);
            spread(userId, "LOVE", "FAILED", 4, 5, 6);
            spread(userId, "SELF", "DRAWN", 7, 8, 9);
            spread(userId, "CAREER", "CREATED", 10, 11, 12);
            spread(userId, "FINANCE", "STOPPED_CRISIS", 13, 14, 15, 16, 17);

            assertThat(repository.countSpreadsByTopic(userId))
                    .containsExactly(
                            new TopicCount("LOVE", 2),
                            new TopicCount("CAREER", 1),
                            new TopicCount("FINANCE", 1),
                            new TopicCount("SELF", 1));
        }

        @Test
        void neverMixesInSpreadsOfAnotherUser() {
            UUID userA = createUser();
            UUID userB = createUser();
            spread(userA, "LOVE", "COMPLETED", 1, 2, 3);
            spread(userB, "SELF", "COMPLETED", 1, 2, 3);
            spread(userB, "SELF", "COMPLETED", 4, 5, 6);

            assertThat(repository.countSpreadsByTopic(userA)).containsExactly(new TopicCount("LOVE", 1));
        }
    }

    @Nested
    class TopCards {

        private String code(int cardId) {
            return scalar(String.class, "SELECT code FROM card WHERE id = ?", cardId);
        }

        @Test
        void isEmptyWithoutReadings() {
            assertThat(repository.findTopCards(createUser(), 3)).isEmpty();
        }

        @Test
        void countsDailyAndSpreadCardsTogetherByCountThenCardId() {
            UUID userId = createUser();
            fixtures.daily(userId, TODAY, NOW, IN_A_WEEK, 20, true);
            fixtures.daily(userId, TODAY.minusDays(1), NOW, IN_A_WEEK, 20, false);
            spread(userId, "LOVE", "COMPLETED", 20, 5, 9);
            spread(userId, "SELF", "COMPLETED", 9, 5, 30);
            spread(userId, "SELF", "COMPLETED", 9, 31, 32);

            assertThat(repository.findTopCards(userId, 3))
                    .containsExactly(
                            new TopCard(code(9), 3),
                            new TopCard(code(20), 3),
                            new TopCard(code(5), 2));
        }

        @Test
        void limitsTheListAndBreaksTiesByAscendingCardId() {
            UUID userId = createUser();
            spread(userId, "LOVE", "COMPLETED", 40, 3, 22);

            assertThat(repository.findTopCards(userId, 3))
                    .containsExactly(new TopCard(code(3), 1), new TopCard(code(22), 1), new TopCard(code(40), 1));
            assertThat(repository.findTopCards(userId, 2)).hasSize(2);
        }

        @Test
        void returnsTheRealCardCode() {
            UUID userId = createUser();
            fixtures.daily(userId, TODAY, NOW, IN_A_WEEK, 0, false);

            assertThat(repository.findTopCards(userId, 3)).containsExactly(new TopCard("THE_FOOL", 1));
        }

        @Test
        void neverMixesInCardsOfAnotherUser() {
            UUID userA = createUser();
            UUID userB = createUser();
            fixtures.daily(userA, TODAY, NOW, IN_A_WEEK, 1, false);
            spread(userB, "LOVE", "COMPLETED", 1, 2, 3);
            spread(userB, "LOVE", "COMPLETED", 1, 2, 3);

            assertThat(repository.findTopCards(userA, 3)).containsExactly(new TopCard(code(1), 1));
        }

        @Test
        void countsACardOnceEvenWhenItIsDrawnUprightAndReversed() {
            UUID userId = createUser();
            fixtures.daily(userId, TODAY, NOW, IN_A_WEEK, 7, true);
            fixtures.daily(userId, TODAY.minusDays(1), NOW, IN_A_WEEK, 7, false);

            assertThat(repository.findTopCards(userId, 3)).containsExactly(new TopCard(code(7), 2));
        }
    }
}
