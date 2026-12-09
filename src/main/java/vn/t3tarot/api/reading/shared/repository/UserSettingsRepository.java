package vn.t3tarot.api.reading.shared.repository;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.reading.shared.entity.UserSettings;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

@Repository
@RequiredArgsConstructor
public class UserSettingsRepository {

    private static final String SELECT_ACTIVE_SETTINGS = """
            SELECT reversal_mode, question_retention_days
            FROM app_user
            WHERE id = :userId AND status = 'ACTIVE'
            """;

    private final JdbcClient jdbcClient;

    public Optional<UserSettings> findActive(UUID userId) {
        return jdbcClient.sql(SELECT_ACTIVE_SETTINGS)
                .param("userId", userId)
                .query((rs, rowNum) -> new UserSettings(
                        ReversalMode.valueOf(rs.getString("reversal_mode")), rs.getInt("question_retention_days")))
                .optional();
    }
}
