package vn.t3tarot.api.reading.dailycard.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.dailycard.entity.DrawnCard;
import vn.t3tarot.api.reading.dailycard.entity.NewDailyReading;
import vn.t3tarot.api.reading.shared.entity.UserSettings;
import vn.t3tarot.api.reading.shared.repository.UserSettingsRepository;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

class ReadingHotPathRepositoryTest extends ApiIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 21);
    private static final Instant DRAWN_AT = Instant.parse("2026-11-21T05:00:00Z");
    private static final String DECK_ID = "rws";

    @Autowired
    private ReadingHotPathRepository readings;

    @Autowired
    private UserSettingsRepository userSettings;

    private int contentVersionId;

    @BeforeEach
    void provideContent() {
        contentVersionId = ensureActiveContent();
    }

    private NewDailyReading newReading(UUID userId, LocalDate drawDate, UUID idempotencyKey) {
        return new NewDailyReading(
                UUID.randomUUID(),
                userId,
                drawDate,
                ReversalMode.BLOCKED,
                DECK_ID,
                contentVersionId,
                idempotencyKey,
                DRAWN_AT,
                DRAWN_AT.plusSeconds(7 * 86_400L));
    }

    @Nested
    class InsertDailyIfAbsent {

        @Test
        void returnsTheNewIdForTheFirstInsertAndNothingForTheSecond() {
            UUID userId = createUser();
            NewDailyReading first = newReading(userId, DAY, UUID.randomUUID());
            NewDailyReading second = newReading(userId, DAY, UUID.randomUUID());

            Optional<UUID> firstResult = readings.insertDailyIfAbsent(first);
            Optional<UUID> secondResult = readings.insertDailyIfAbsent(second);

            assertThat(firstResult).contains(first.id());
            assertThat(secondResult).isEmpty();
            assertThat(scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId)).isEqualTo(1);
        }

        @Test
        void allowsTheSameUserOnAnotherDayAndTheSameDayForAnotherUser() {
            UUID userA = createUser();
            UUID userB = createUser();

            assertThat(readings.insertDailyIfAbsent(newReading(userA, DAY, UUID.randomUUID()))).isPresent();
            assertThat(readings.insertDailyIfAbsent(newReading(userA, DAY.plusDays(1), UUID.randomUUID())))
                    .isPresent();
            assertThat(readings.insertDailyIfAbsent(newReading(userB, DAY, UUID.randomUUID()))).isPresent();
        }

        @Test
        void insertsNothingWhenTheKeyWasUsedOnAnotherDay() {
            UUID userId = createUser();
            UUID key = UUID.randomUUID();
            readings.insertDailyIfAbsent(newReading(userId, DAY, key));

            assertThat(readings.insertDailyIfAbsent(newReading(userId, DAY.plusDays(1), key))).isEmpty();
            assertThat(scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId)).isEqualTo(1);
        }

        @Test
        void allowsTheSameKeyForDifferentUsers() {
            UUID key = UUID.randomUUID();

            assertThat(readings.insertDailyIfAbsent(newReading(createUser(), DAY, key))).isPresent();
            assertThat(readings.insertDailyIfAbsent(newReading(createUser(), DAY, key))).isPresent();
        }
    }

    @Nested
    class FindDaily {

        @Test
        void hidesAReadingThatHasNoCardYet() {
            UUID userId = createUser();
            readings.insertDailyIfAbsent(newReading(userId, DAY, UUID.randomUUID()));

            assertThat(readings.findDaily(userId, DAY)).isEmpty();
        }

        @Test
        void returnsTheReadingWithItsCard() {
            UUID userId = createUser();
            NewDailyReading reading = newReading(userId, DAY, UUID.randomUUID());
            readings.insertDailyIfAbsent(reading);
            readings.insertDailyCard(reading.id(), new DrawnCard(16, true), DECK_ID, DRAWN_AT);

            assertThat(readings.findDaily(userId, DAY))
                    .contains(new DailyReading(reading.id(), DAY, ReadingStatus.DRAWN, 16, true));
        }

        @Test
        void neverReturnsTheReadingOfAnotherUserOrAnotherDay() {
            UUID owner = createUser();
            NewDailyReading reading = newReading(owner, DAY, UUID.randomUUID());
            readings.insertDailyIfAbsent(reading);
            readings.insertDailyCard(reading.id(), new DrawnCard(3, false), DECK_ID, DRAWN_AT);

            assertThat(readings.findDaily(createUser(), DAY)).isEmpty();
            assertThat(readings.findDaily(owner, DAY.plusDays(1))).isEmpty();
        }
    }

    @Nested
    class FindActiveUserSettings {

        @Test
        void returnsModeAndRetentionOfAnActiveUser() {
            UUID userId = createUser("OFF", 21, "ACTIVE");

            assertThat(userSettings.findActive(userId)).contains(new UserSettings(ReversalMode.OFF, 21));
        }

        @Test
        void returnsNothingForLockedDeletedOrUnknownUsers() {
            assertThat(userSettings.findActive(createUser("BLOCKED", 7, "LOCKED"))).isEmpty();
            assertThat(userSettings.findActive(createUser("BLOCKED", 7, "DELETED"))).isEmpty();
            assertThat(userSettings.findActive(UUID.randomUUID())).isEmpty();
        }
    }
}
