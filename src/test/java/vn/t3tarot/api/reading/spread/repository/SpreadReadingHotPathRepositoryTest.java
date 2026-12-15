package vn.t3tarot.api.reading.spread.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.ReadingFixtures;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;
import vn.t3tarot.api.reading.spread.entity.NewSpreadReading;
import vn.t3tarot.api.reading.spread.entity.SpreadCard;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadCard;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadReading;

class SpreadReadingHotPathRepositoryTest extends ApiIntegrationTest {

    private static final Instant DRAWN_AT = Instant.parse("2026-11-21T05:00:00Z");
    private static final String DECK_ID = "rws";

    @Autowired
    private SpreadReadingHotPathRepository readings;

    private int contentVersionId;

    @BeforeEach
    void provideContent() {
        contentVersionId = ensureActiveContent();
    }

    private NewSpreadReading newReading(UUID userId, UUID idempotencyKey) {
        return new NewSpreadReading(
                UUID.randomUUID(),
                userId,
                SpreadType.SEVEN_CARD,
                MeaningTopic.CAREER,
                TimeFrame.THREE_MONTHS,
                ReversalMode.BLOCKED,
                DECK_ID,
                contentVersionId,
                idempotencyKey,
                DRAWN_AT,
                DRAWN_AT.plus(Duration.ofDays(7)),
                35,
                "2026-12-v1",
                3);
    }

    private static List<SpreadCard> sevenCards() {
        return List.of(
                new SpreadCard(0, CardPosition.POSITION_1, 10, false, 5),
                new SpreadCard(1, CardPosition.POSITION_2, 20, true, 6),
                new SpreadCard(2, CardPosition.POSITION_3, 30, false, 7),
                new SpreadCard(3, CardPosition.POSITION_4, 40, true, 8),
                new SpreadCard(4, CardPosition.POSITION_5, 50, false, 9),
                new SpreadCard(5, CardPosition.POSITION_6, 60, true, 10),
                new SpreadCard(6, CardPosition.POSITION_7, 70, false, 77));
    }

    private static Instant instantAt(DocumentContext row, String column) {
        return OffsetDateTime.parse(row.read("$." + column, String.class)).toInstant();
    }

    @Test
    void insertsTheSpreadReadingWithItsSnapshotAndPriceColumns() {
        UUID userId = createUser();
        NewSpreadReading reading = newReading(userId, UUID.randomUUID());

        Optional<UUID> inserted = readings.insertIfAbsent(reading);

        assertThat(inserted).contains(reading.id());
        String json = scalar(String.class, "SELECT to_jsonb(r) FROM reading r WHERE r.id = ?", reading.id());
        DocumentContext document = JsonPath.parse(json);
        assertThat(document.read("$.user_id", String.class)).isEqualTo(userId.toString());
        assertThat(document.read("$.kind", String.class)).isEqualTo("SPREAD");
        assertThat(document.read("$.spread_type", String.class)).isEqualTo("SEVEN_CARD");
        assertThat(document.read("$.topic", String.class)).isEqualTo("CAREER");
        assertThat(document.read("$.time_frame", String.class)).isEqualTo("THREE_MONTHS");
        assertThat(document.read("$.status", String.class)).isEqualTo("DRAWN");
        assertThat(document.read("$.reversal_mode", String.class)).isEqualTo("BLOCKED");
        assertThat(document.read("$.deck_id", String.class)).isEqualTo(DECK_ID);
        assertThat(document.read("$.content_version_id", Integer.class)).isEqualTo(contentVersionId);
        assertThat(document.read("$.idempotency_key", String.class)).isEqualTo(reading.idempotencyKey().toString());
        assertThat(document.read("$.credit_cost", Integer.class)).isEqualTo(35);
        assertThat(document.read("$.price_version", String.class)).isEqualTo("2026-12-v1");
        assertThat(document.read("$.question_limit", Integer.class)).isEqualTo(3);
        assertThat(document.read("$.followup_count", Integer.class)).isZero();
        assertThat(document.read("$.draw_date", Object.class)).isNull();
        assertThat(document.read("$.quota_week_start", Object.class)).isNull();
        assertThat(instantAt(document, "drawn_at")).isEqualTo(DRAWN_AT);
        assertThat(instantAt(document, "created_at")).isEqualTo(DRAWN_AT);
        assertThat(instantAt(document, "question_expires_at"))
                .isEqualTo(DRAWN_AT.plus(Duration.ofDays(7)));
    }

    @Test
    void doesNothingWhenTheSameUserReusesTheKey() {
        UUID userId = createUser();
        UUID key = UUID.randomUUID();
        NewSpreadReading first = newReading(userId, key);
        readings.insertIfAbsent(first);

        Optional<UUID> second = readings.insertIfAbsent(newReading(userId, key));

        assertThat(second).isEmpty();
        assertThat(scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId)).isEqualTo(1);
    }

    @Test
    void letsTwoUsersUseTheSameKeyIndependently() {
        UUID key = UUID.randomUUID();

        Optional<UUID> forFirst = readings.insertIfAbsent(newReading(createUser(), key));
        Optional<UUID> forSecond = readings.insertIfAbsent(newReading(createUser(), key));

        assertThat(forFirst).isPresent();
        assertThat(forSecond).isPresent();
    }

    @Test
    void doesNothingWhenTheKeyBelongsToTheDailyCardOfTheSameUser() {
        UUID userId = createUser();
        ReadingFixtures fixtures = new ReadingFixtures(jdbcClient, contentVersionId);
        UUID dailyId = fixtures.daily(userId, LocalDate.of(2026, 11, 21), DRAWN_AT, DRAWN_AT.plusSeconds(60), 0, false);
        UUID dailyKey = scalar(UUID.class, "SELECT idempotency_key FROM reading WHERE id = ?", dailyId);

        Optional<UUID> inserted = readings.insertIfAbsent(newReading(userId, dailyKey));

        assertThat(inserted).isEmpty();
    }

    @Test
    void storesCardsInSpreadOrderWithPickedIndexesAndTheQuestion() {
        UUID userId = createUser();
        NewSpreadReading reading = newReading(userId, UUID.randomUUID());
        readings.insertIfAbsent(reading);

        sevenCards().forEach(card -> readings.insertCard(reading.id(), card, DECK_ID, DRAWN_AT));
        readings.insertQuestion(reading.id(), "Placeholder question", DRAWN_AT);

        assertThat(scalar(Integer.class, "SELECT count(*) FROM reading_card WHERE reading_id = ?", reading.id()))
                .isEqualTo(7);
        assertThat(scalar(
                        String.class,
                        "SELECT question_text FROM reading_content WHERE reading_id = ?",
                        reading.id()))
                .isEqualTo("Placeholder question");
        assertThat(scalar(
                        Integer.class,
                        "SELECT picked_index FROM reading_card WHERE reading_id = ? AND position = 'POSITION_7'",
                        reading.id()))
                .isEqualTo(77);
    }

    @Test
    void findsTheReadingByKeyTogetherWithItsCardsInOrder() {
        UUID userId = createUser();
        UUID key = UUID.randomUUID();
        NewSpreadReading reading = newReading(userId, key);
        readings.insertIfAbsent(reading);
        sevenCards().forEach(card -> readings.insertCard(reading.id(), card, DECK_ID, DRAWN_AT));

        StoredSpreadReading found = readings.findByKey(userId, key).orElseThrow();

        assertThat(found.readingId()).isEqualTo(reading.id());
        assertThat(found.kind()).isEqualTo(ReadingKind.SPREAD);
        assertThat(found.spreadType()).isEqualTo(SpreadType.SEVEN_CARD);
        assertThat(found.topic()).isEqualTo(MeaningTopic.CAREER);
        assertThat(found.timeFrame()).isEqualTo(TimeFrame.THREE_MONTHS);
        assertThat(found.status()).isEqualTo(ReadingStatus.DRAWN);
        assertThat(found.questionLimit()).isEqualTo(3);
        assertThat(found.creditCost()).isEqualTo(35);
        assertThat(found.priceVersion()).isEqualTo("2026-12-v1");
        assertThat(found.cards()).extracting(StoredSpreadCard::positionIndex).containsExactly(0, 1, 2, 3, 4, 5, 6);
        assertThat(found.cards()).extracting(StoredSpreadCard::cardId).containsExactly(10, 20, 30, 40, 50, 60, 70);
        assertThat(found.cards()).extracting(StoredSpreadCard::pickedIndex).containsExactly(5, 6, 7, 8, 9, 10, 77);
        assertThat(found.cards())
                .extracting(StoredSpreadCard::isReversed)
                .containsExactly(false, true, false, true, false, true, false);
        assertThat(found.cards().get(6).position()).isEqualTo(CardPosition.POSITION_7);
    }

    @Test
    void doesNotFindTheReadingOfAnotherUserByItsKey() {
        UUID owner = createUser();
        UUID stranger = createUser();
        UUID key = UUID.randomUUID();
        readings.insertIfAbsent(newReading(owner, key));

        assertThat(readings.findByKey(stranger, key)).isEmpty();
    }

    @Test
    void findsNothingForAnUnknownKey() {
        assertThat(readings.findByKey(createUser(), UUID.randomUUID())).isEmpty();
    }

    @Test
    void findsTheDailyCardSoTheCallerCanTellItIsNotASpread() {
        UUID userId = createUser();
        ReadingFixtures fixtures = new ReadingFixtures(jdbcClient, contentVersionId);
        UUID dailyId = fixtures.daily(userId, LocalDate.of(2026, 11, 21), DRAWN_AT, DRAWN_AT.plusSeconds(60), 5, true);
        UUID dailyKey = scalar(UUID.class, "SELECT idempotency_key FROM reading WHERE id = ?", dailyId);

        StoredSpreadReading found = readings.findByKey(userId, dailyKey).orElseThrow();

        assertThat(found.kind()).isEqualTo(ReadingKind.DAILY);
        assertThat(found.timeFrame()).isNull();
        assertThat(found.cards()).extracting(StoredSpreadCard::pickedIndex).containsExactly((Integer) null);
    }

    @Test
    void refusesTheSamePickedIndexTwiceInOneReading() {
        UUID userId = createUser();
        NewSpreadReading reading = newReading(userId, UUID.randomUUID());
        readings.insertIfAbsent(reading);
        readings.insertCard(reading.id(), new SpreadCard(0, CardPosition.POSITION_1, 10, false, 5), DECK_ID, DRAWN_AT);

        assertThatThrownBy(() -> readings.insertCard(
                        reading.id(), new SpreadCard(1, CardPosition.POSITION_2, 11, false, 5), DECK_ID, DRAWN_AT))
                .isInstanceOf(DuplicateKeyException.class);
    }
}
