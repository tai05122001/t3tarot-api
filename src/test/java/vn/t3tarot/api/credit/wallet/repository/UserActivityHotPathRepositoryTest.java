package vn.t3tarot.api.credit.wallet.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.credit.CreditIntegrationTest;

class UserActivityHotPathRepositoryTest extends CreditIntegrationTest {

    @Autowired
    private UserActivityHotPathRepository activity;

    private long rowsOf(UUID userId) {
        return scalar(Long.class, "SELECT count(*) FROM user_daily_activity WHERE user_id = ?", userId);
    }

    @Test
    void insertsOneRowPerUserAndDay() {
        UUID userId = createUser();

        assertThat(activity.insertIfAbsent(userId, day(3))).isTrue();
        assertThat(activity.insertIfAbsent(userId, day(3))).isFalse();
        assertThat(activity.insertIfAbsent(userId, day(4))).isTrue();

        assertThat(rowsOf(userId)).isEqualTo(2);
    }

    @Test
    void keepsDaysOfDifferentUsersApart() {
        UUID first = createUser();
        UUID second = createUser();

        assertThat(activity.insertIfAbsent(first, day(3))).isTrue();
        assertThat(activity.insertIfAbsent(second, day(3))).isTrue();
    }

    @Test
    void existsBetweenIncludesTheFirstDayAndExcludesTheEndDay() {
        UUID userId = createUser();
        recordActivity(userId, day(5));

        assertThat(activity.existsBetween(userId, day(5), day(6))).isTrue();
        assertThat(activity.existsBetween(userId, day(1), day(5))).isFalse();
        assertThat(activity.existsBetween(userId, day(6), day(12))).isFalse();
        assertThat(activity.existsBetween(userId, day(1), day(12))).isTrue();
    }

    @Test
    void existsBetweenIgnoresOtherUsers() {
        UUID userId = createUser();
        UUID other = createUser();
        recordActivity(other, day(5));

        assertThat(activity.existsBetween(userId, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)))
                .isFalse();
    }

    @Test
    void existsBetweenIsFalseForAnEmptyRange() {
        UUID userId = createUser();
        recordActivity(userId, day(5));

        assertThat(activity.existsBetween(userId, day(5), day(5))).isFalse();
    }
}
