package vn.t3tarot.api.credit.wallet.repository;

import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class UserActivityHotPathRepository {

    private static final String INSERT_IF_ABSENT = """
            INSERT INTO user_daily_activity (user_id, activity_date)
            VALUES (:userId, :activityDate)
            ON CONFLICT (user_id, activity_date) DO NOTHING
            """;

    private static final String EXISTS_BETWEEN = """
            SELECT EXISTS (
                SELECT 1 FROM user_daily_activity
                WHERE user_id = :userId AND activity_date >= :fromDate AND activity_date < :beforeDate)
            """;

    private final JdbcClient jdbcClient;

    public boolean insertIfAbsent(UUID userId, LocalDate activityDate) {
        return jdbcClient.sql(INSERT_IF_ABSENT)
                .param("userId", userId)
                .param("activityDate", activityDate)
                .update() == 1;
    }

    public boolean existsBetween(UUID userId, LocalDate fromDate, LocalDate beforeDate) {
        return Boolean.TRUE.equals(jdbcClient.sql(EXISTS_BETWEEN)
                .param("userId", userId)
                .param("fromDate", fromDate)
                .param("beforeDate", beforeDate)
                .query(Boolean.class)
                .single());
    }
}
