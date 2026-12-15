package vn.t3tarot.api.reading.history.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.reading.ReadingFixtures;
import vn.t3tarot.api.reading.history.entity.ReadingSummary;
import vn.t3tarot.api.reading.history.entity.StoredReadingCard;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;

class ReadingHistoryRepositoryTest extends ApiIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-11-21T05:00:00Z");
    private static final Instant IN_A_WEEK = NOW.plus(Duration.ofDays(7));
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 21);

    @Autowired
    private ReadingHistoryRepository repository;

    private ReadingFixtures fixtures;

    @BeforeEach
    void provideFixtures() {
        fixtures = new ReadingFixtures(jdbcClient, ensureActiveContent());
    }

    @Test
    void countsOnlyReadingsOfTheUser() {
        UUID userA = createUser();
        UUID userB = createUser();
        fixtures.daily(userA, TODAY, NOW, IN_A_WEEK, 1, false);
        fixtures.daily(userA, TODAY.minusDays(1), NOW.minusSeconds(60), IN_A_WEEK, 2, false);
        fixtures.daily(userB, TODAY, NOW, IN_A_WEEK, 3, false);

        assertThat(repository.countByUser(userA)).isEqualTo(2);
        assertThat(repository.countByUser(userB)).isEqualTo(1);
        assertThat(repository.countByUser(UUID.randomUUID())).isZero();
    }

    @Test
    void pagesNewestFirstWithAnOffset() {
        UUID userId = createUser();
        UUID oldest = fixtures.daily(userId, TODAY.minusDays(2), NOW.minusSeconds(120), IN_A_WEEK, 1, false);
        UUID middle = fixtures.daily(userId, TODAY.minusDays(1), NOW.minusSeconds(60), IN_A_WEEK, 2, false);
        UUID newest = fixtures.daily(userId, TODAY, NOW, IN_A_WEEK, 3, false);

        assertThat(repository.findPage(userId, NOW, 2, 0)).extracting(ReadingSummary::readingId)
                .containsExactly(newest, middle);
        assertThat(repository.findPage(userId, NOW, 2, 2)).extracting(ReadingSummary::readingId)
                .containsExactly(oldest);
        assertThat(repository.findPage(userId, NOW, 2, 4)).isEmpty();
    }

    @Test
    void doesNotReturnReadingsOfAnotherUserInAPage() {
        UUID owner = createUser();
        fixtures.daily(owner, TODAY, NOW, IN_A_WEEK, 3, false);

        assertThat(repository.findPage(createUser(), NOW, 20, 0)).isEmpty();
    }

    @Test
    void findsADetailOnlyForItsOwner() {
        UUID owner = createUser();
        UUID readingId = fixtures.daily(owner, TODAY, NOW, IN_A_WEEK, 3, false);

        assertThat(repository.findDetail(readingId, owner, NOW)).isPresent();
        assertThat(repository.findDetail(readingId, createUser(), NOW)).isEmpty();
        assertThat(repository.findDetail(UUID.randomUUID(), owner, NOW)).isEmpty();
    }

    @Test
    void returnsCardsOnlyForTheOwnerAndNothingForNoIds() {
        UUID owner = createUser();
        UUID readingId = fixtures.daily(owner, TODAY, NOW, IN_A_WEEK, 3, true);

        assertThat(repository.findCards(owner, List.of(readingId)))
                .containsExactly(new StoredReadingCard(readingId, CardPosition.DAILY, 3, true));
        assertThat(repository.findCards(createUser(), List.of(readingId))).isEmpty();
        assertThat(repository.findCards(owner, List.of())).isEmpty();
    }

    @Test
    void returnsContentOnlyForTheOwnerWhileItIsRetained() {
        UUID owner = createUser();
        UUID readingId = fixtures.daily(owner, TODAY, NOW, IN_A_WEEK, 3, false);
        fixtures.content(readingId, "question", "[]", "overview", "[]");

        assertThat(repository.findContent(readingId, owner, NOW)).isPresent();
        assertThat(repository.findContent(readingId, createUser(), NOW)).isEmpty();
        assertThat(repository.findContent(readingId, owner, IN_A_WEEK)).isEmpty();
    }

    @Test
    void recognisesActiveAccountsOnly() {
        assertThat(repository.isActiveUser(createUser("BLOCKED", 7, "ACTIVE"))).isTrue();
        assertThat(repository.isActiveUser(createUser("BLOCKED", 7, "LOCKED"))).isFalse();
        assertThat(repository.isActiveUser(createUser("BLOCKED", 7, "DELETED"))).isFalse();
        assertThat(repository.isActiveUser(UUID.randomUUID())).isFalse();
    }
}
