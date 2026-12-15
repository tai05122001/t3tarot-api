package vn.t3tarot.api.identity.profile.repository;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.identity.profile.entity.AvatarSelection;
import vn.t3tarot.api.identity.profile.entity.Profile;

@Repository
@RequiredArgsConstructor
public class ProfileRepository {

    private static final String SELECT_ACTIVE = """
            SELECT %s
            FROM app_user u
            WHERE u.id = :userId AND u.status = 'ACTIVE'
            """.formatted(ProfileProjection.SELECT_COLUMNS);

    private static final String SELECT_ACTIVE_AVATAR = """
            SELECT u.avatar_code
            FROM app_user u
            WHERE u.id = :userId AND u.status = 'ACTIVE'
            """;

    private final JdbcClient jdbcClient;

    public Optional<AvatarSelection> findActiveAvatarSelection(UUID userId) {
        return jdbcClient.sql(SELECT_ACTIVE_AVATAR)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> new AvatarSelection(resultSet.getString("avatar_code")))
                .optional();
    }

    public Optional<Profile> findActive(UUID userId) {
        return jdbcClient.sql(SELECT_ACTIVE)
                .param("userId", userId)
                .query(ProfileProjection::map)
                .optional();
    }
}
