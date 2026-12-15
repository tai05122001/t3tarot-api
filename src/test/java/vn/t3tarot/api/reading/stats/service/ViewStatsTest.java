package vn.t3tarot.api.reading.stats.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.reading.stats.dto.response.StatsResponse;
import vn.t3tarot.api.reading.stats.dto.response.TopCardResponse;
import vn.t3tarot.api.reading.stats.dto.response.TopicShareResponse;
import vn.t3tarot.api.reading.stats.entity.ReadingTotals;
import vn.t3tarot.api.reading.stats.entity.TopCard;
import vn.t3tarot.api.reading.stats.entity.TopicCount;
import vn.t3tarot.api.reading.stats.repository.StatsRepository;

class ViewStatsTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final Instant LAST_SECOND_DEC_14_VN = Instant.parse("2026-12-14T16:59:59Z");
    private static final Instant FIRST_SECOND_DEC_15_VN = Instant.parse("2026-12-14T17:00:00Z");

    private final StatsRepository stats = mock(StatsRepository.class);

    private ViewStats viewStatsAt(Instant now) {
        return new ViewStats(new VietnamClock(Clock.fixed(now, ZoneOffset.UTC)), stats);
    }

    private void givenMemberSince(Instant memberSince) {
        when(stats.findActiveMemberSince(USER_A)).thenReturn(Optional.of(memberSince));
        when(stats.findTotals(USER_A)).thenReturn(new ReadingTotals(0, 0));
        when(stats.countSpreadsByTopic(USER_A)).thenReturn(List.of());
        when(stats.findTopCards(USER_A, 3)).thenReturn(List.of());
    }

    @Test
    void assemblesEveryFigureFromTheRepository() {
        givenMemberSince(Instant.parse("2026-11-14T05:00:00Z"));
        when(stats.findTotals(USER_A)).thenReturn(new ReadingTotals(9, 2));
        when(stats.countDailyStreak(USER_A, LocalDate.of(2026, 12, 14))).thenReturn(4);
        when(stats.countSpreadsByTopic(USER_A)).thenReturn(List.of(new TopicCount("LOVE", 3), new TopicCount("SELF", 1)));
        when(stats.findTopCards(USER_A, 3)).thenReturn(List.of(new TopCard("THE_FOOL", 3), new TopCard("THE_TOWER", 1)));

        StatsResponse response = viewStatsAt(Instant.parse("2026-12-14T05:00:00Z")).execute(USER_A);

        assertThat(response.readingCount()).isEqualTo(9);
        assertThat(response.streakDays()).isEqualTo(4);
        assertThat(response.followupCount()).isEqualTo(2);
        assertThat(response.memberDays()).isEqualTo(30);
        assertThat(response.topics())
                .containsExactly(new TopicShareResponse("LOVE", 75), new TopicShareResponse("SELF", 25));
        assertThat(response.topCards())
                .containsExactly(new TopCardResponse("THE_FOOL", 3), new TopCardResponse("THE_TOWER", 1));
    }

    @Test
    void returnsEmptyListsAndZerosForANewAccount() {
        givenMemberSince(Instant.parse("2026-12-14T05:00:00Z"));

        StatsResponse response = viewStatsAt(Instant.parse("2026-12-14T05:01:00Z")).execute(USER_A);

        assertThat(response.readingCount()).isZero();
        assertThat(response.streakDays()).isZero();
        assertThat(response.followupCount()).isZero();
        assertThat(response.memberDays()).isZero();
        assertThat(response.topics()).isEmpty();
        assertThat(response.topCards()).isEmpty();
    }

    @Test
    void countsZeroMemberDaysOnTheRegistrationDayUpToTheLastSecondInVietnam() {
        givenMemberSince(Instant.parse("2026-12-13T17:00:00Z"));

        assertThat(viewStatsAt(LAST_SECOND_DEC_14_VN).execute(USER_A).memberDays()).isZero();
    }

    @Test
    void countsTheNextVietnameseDayAtMidnightEvenThoughOnlyASecondPassed() {
        givenMemberSince(LAST_SECOND_DEC_14_VN);

        assertThat(viewStatsAt(FIRST_SECOND_DEC_15_VN).execute(USER_A).memberDays()).isEqualTo(1);
    }

    @Test
    void measuresTheRegistrationDayInVietnamNotInUtc() {
        givenMemberSince(Instant.parse("2026-12-13T20:00:00Z"));

        assertThat(viewStatsAt(Instant.parse("2026-12-14T05:00:00Z")).execute(USER_A).memberDays()).isZero();
    }

    @Test
    void neverReportsNegativeMemberDays() {
        givenMemberSince(Instant.parse("2026-12-20T05:00:00Z"));

        assertThat(viewStatsAt(Instant.parse("2026-12-14T05:00:00Z")).execute(USER_A).memberDays()).isZero();
    }

    @Test
    void passesTheVietnameseDateAcrossTheMidnightBoundaryToTheStreakQuery() {
        givenMemberSince(Instant.parse("2026-11-14T05:00:00Z"));

        viewStatsAt(LAST_SECOND_DEC_14_VN).execute(USER_A);
        viewStatsAt(FIRST_SECOND_DEC_15_VN).execute(USER_A);

        verify(stats).countDailyStreak(USER_A, LocalDate.of(2026, 12, 14));
        verify(stats).countDailyStreak(USER_A, LocalDate.of(2026, 12, 15));
    }

    @Test
    void refusesAnAccountThatIsNotActiveWithoutRunningAnyOtherQuery() {
        when(stats.findActiveMemberSince(USER_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> viewStatsAt(FIRST_SECOND_DEC_15_VN).execute(USER_A))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.FORBIDDEN));
        verify(stats).findActiveMemberSince(USER_A);
        verifyNoMoreInteractions(stats);
    }
}
