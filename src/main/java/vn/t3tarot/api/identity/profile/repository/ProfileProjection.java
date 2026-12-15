package vn.t3tarot.api.identity.profile.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

final class ProfileProjection {

    static final String SELECT_COLUMNS = """
            u.id, u.display_name, u.reversal_mode, u.question_retention_days, u.created_at,
            u.phone_e164, u.avatar_code, u.birth_date,
            (SELECT pc.username FROM password_credential pc WHERE pc.user_id = u.id) AS username,
            (SELECT ui.email_normalized
             FROM user_identity ui
             WHERE ui.user_id = u.id AND ui.provider IN ('EMAIL', 'GOOGLE')
               AND ui.verified_at IS NOT NULL AND ui.email_normalized IS NOT NULL
             ORDER BY CASE ui.provider WHEN 'EMAIL' THEN 0 ELSE 1 END, ui.created_at, ui.id
             LIMIT 1) AS email
            """;

    private ProfileProjection() {
    }

    static Profile map(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Profile(
                resultSet.getObject("id", UUID.class),
                resultSet.getString("username"),
                resultSet.getString("display_name"),
                resultSet.getString("email"),
                ReversalMode.valueOf(resultSet.getString("reversal_mode")),
                resultSet.getInt("question_retention_days"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getString("phone_e164"),
                resultSet.getString("avatar_code"),
                resultSet.getObject("birth_date", LocalDate.class));
    }
}
