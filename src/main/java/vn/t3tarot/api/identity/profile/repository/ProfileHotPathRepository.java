package vn.t3tarot.api.identity.profile.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.entity.ProfileChange;
import vn.t3tarot.api.identity.shared.repository.SqlTimestamps;

@Repository
@RequiredArgsConstructor
public class ProfileHotPathRepository {

    private static final String UPDATE_ACTIVE = """
            WITH u AS (
                UPDATE app_user
                SET display_name = COALESCE(CAST(:displayName AS varchar), display_name),
                    reversal_mode = COALESCE(CAST(:reversalMode AS varchar), reversal_mode),
                    phone_e164 = CASE WHEN :phoneProvided THEN CAST(:phone AS varchar) ELSE phone_e164 END,
                    avatar_code = CASE WHEN :avatarCodeProvided THEN CAST(:avatarCode AS varchar) ELSE avatar_code END,
                    birth_date = CASE WHEN :birthDateProvided THEN CAST(:birthDate AS date) ELSE birth_date END,
                    updated_at = :now
                WHERE id = :userId AND status = 'ACTIVE'
                RETURNING id, display_name, reversal_mode, question_retention_days, created_at,
                          phone_e164, avatar_code, birth_date
            )
            SELECT %s
            FROM u
            """.formatted(ProfileProjection.SELECT_COLUMNS);

    private final JdbcClient jdbcClient;

    public Optional<Profile> update(UUID userId, ProfileChange change, Instant now) {
        return jdbcClient.sql(UPDATE_ACTIVE)
                .param("userId", userId)
                .param("displayName", change.displayName())
                .param("reversalMode", change.reversalMode() == null ? null : change.reversalMode().name())
                .param("phoneProvided", change.phone().provided())
                .param("phone", change.phone().value())
                .param("avatarCodeProvided", change.avatarCode().provided())
                .param("avatarCode", change.avatarCode().value())
                .param("birthDateProvided", change.birthDate().provided())
                .param("birthDate", change.birthDate().value())
                .param("now", SqlTimestamps.of(now))
                .query(ProfileProjection::map)
                .optional();
    }
}
