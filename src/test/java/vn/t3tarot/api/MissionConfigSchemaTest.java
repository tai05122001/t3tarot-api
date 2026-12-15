package vn.t3tarot.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class MissionConfigSchemaTest extends ApiIntegrationTest {

    private static final LocalDate SEED_EFFECTIVE_FROM = LocalDate.of(2026, 1, 1);

    public record DefinitionRow(String code, String group, boolean enabled, int revision) {
    }

    public record VersionRow(
            String code, int version, boolean enabled, String group, int sortOrder, long reward, Integer goal,
            LocalDate effectiveFrom) {
    }

    @Autowired
    private PlatformTransactionManager transactionManager;

    private void inRolledBackTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            try {
                work.run();
            } finally {
                status.setRollbackOnly();
            }
        });
    }

    private void insertDefinition(String code, String group) {
        jdbcClient.sql("INSERT INTO mission_definition (code, mission_group) VALUES (:code, :group)")
                .param("code", code)
                .param("group", group)
                .update();
    }

    private void insertVersion(String code, int version, String group, long reward, Integer goal) {
        jdbcClient.sql("""
                        INSERT INTO mission_definition_version (mission_code, version, enabled, mission_group,
                                                                sort_order, reward_tokens, goal, effective_from)
                        VALUES (:code, :version, true, :group, 1, :reward, :goal, DATE '2026-12-10')
                        """)
                .param("code", code)
                .param("version", version)
                .param("group", group)
                .param("reward", reward)
                .param("goal", goal)
                .update();
    }

    @Nested
    class SeedOfTheDefinitions {

        @Test
        void holdsTheSixMissionsOfTheAppWithTheirGroupsAndOnlyAskAndFlipEnabled() {
            List<DefinitionRow> rows = jdbcClient.sql(
                            "SELECT code, mission_group, enabled, revision FROM mission_definition ORDER BY code")
                    .query((rs, rowNum) -> new DefinitionRow(
                            rs.getString("code"),
                            rs.getString("mission_group"),
                            rs.getBoolean("enabled"),
                            rs.getInt("revision")))
                    .list();

            assertThat(rows)
                    .containsExactly(
                            new DefinitionRow("ask", "EXPLORE", true, 1),
                            new DefinitionRow("flip", "DAILY", true, 1),
                            new DefinitionRow("lib", "EXPLORE", false, 1),
                            new DefinitionRow("read", "DAILY", false, 1),
                            new DefinitionRow("rev", "EXPLORE", false, 1),
                            new DefinitionRow("share", "DAILY", false, 1));
        }

        @Test
        void startsWithoutAnIdempotencyKeyOrAnAuthor() {
            assertThat(scalar(Long.class, "SELECT count(*) FROM mission_definition WHERE last_idempotency_key IS NOT NULL OR updated_by IS NOT NULL"))
                    .isZero();
        }

        @Test
        void holdsVersionOneOfEachMissionWithTheMockRewardsAndTheLibraryGoal() {
            List<VersionRow> rows = jdbcClient.sql("""
                            SELECT mission_code, version, enabled, mission_group, sort_order, reward_tokens, goal,
                                   effective_from
                            FROM mission_definition_version ORDER BY sort_order
                            """)
                    .query((rs, rowNum) -> new VersionRow(
                            rs.getString("mission_code"),
                            rs.getInt("version"),
                            rs.getBoolean("enabled"),
                            rs.getString("mission_group"),
                            rs.getInt("sort_order"),
                            rs.getLong("reward_tokens"),
                            rs.getObject("goal", Integer.class),
                            rs.getObject("effective_from", LocalDate.class)))
                    .list();

            assertThat(rows)
                    .containsExactly(
                            new VersionRow("flip", 1, true, "DAILY", 1, 2, null, SEED_EFFECTIVE_FROM),
                            new VersionRow("read", 1, false, "DAILY", 2, 1, null, SEED_EFFECTIVE_FROM),
                            new VersionRow("share", 1, false, "DAILY", 3, 2, null, SEED_EFFECTIVE_FROM),
                            new VersionRow("ask", 1, true, "EXPLORE", 4, 3, null, SEED_EFFECTIVE_FROM),
                            new VersionRow("lib", 1, false, "EXPLORE", 5, 5, 10, SEED_EFFECTIVE_FROM),
                            new VersionRow("rev", 1, false, "EXPLORE", 6, 2, null, SEED_EFFECTIVE_FROM));
        }

        @Test
        void keepsTheCurrentRowInStepWithVersionOne() {
            assertThat(scalar(Long.class, """
                            SELECT count(*) FROM mission_definition d
                            JOIN mission_definition_version v ON v.mission_code = d.code AND v.version = d.revision
                            WHERE v.enabled = d.enabled AND v.mission_group = d.mission_group
                            """))
                    .isEqualTo(6);
        }
    }

    @Nested
    class SeedOfTheSettings {

        @Test
        void holdsTheDailyCapAndTheStreakOfTheMockApp() {
            assertThat(scalar(Long.class, "SELECT daily_cap_tokens FROM mission_settings WHERE id = 1")).isEqualTo(5);
            assertThat(scalar(Integer.class, "SELECT streak_goal_days FROM mission_settings WHERE id = 1")).isEqualTo(7);
            assertThat(scalar(Long.class, "SELECT streak_bonus_tokens FROM mission_settings WHERE id = 1")).isEqualTo(15);
            assertThat(scalar(Integer.class, "SELECT revision FROM mission_settings WHERE id = 1")).isEqualTo(1);
        }

        @Test
        void holdsVersionOneWithTheSameValuesAndAnEffectiveDate() {
            assertThat(scalar(Long.class, """
                            SELECT count(*) FROM mission_settings_version v
                            JOIN mission_settings s ON s.revision = v.version
                            WHERE v.daily_cap_tokens = s.daily_cap_tokens AND v.streak_goal_days = s.streak_goal_days
                              AND v.streak_bonus_tokens = s.streak_bonus_tokens AND v.effective_from = DATE '2026-01-01'
                            """))
                    .isEqualTo(1);
            assertThat(scalar(Long.class, "SELECT count(*) FROM mission_settings_version")).isEqualTo(1);
        }

        @Test
        void allowsOnlyOneCurrentRow() {
            assertThatThrownBy(() -> jdbcClient.sql("""
                            INSERT INTO mission_settings (id, daily_cap_tokens, streak_goal_days, streak_bonus_tokens)
                            VALUES (2, 5, 7, 15)
                            """)
                    .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void rejectsAZeroCapAndAZeroStreakGoalAndANegativeBonus() {
            assertThatThrownBy(() -> jdbcClient.sql("UPDATE mission_settings SET daily_cap_tokens = 0").update())
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbcClient.sql("UPDATE mission_settings SET streak_goal_days = 0").update())
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbcClient.sql("UPDATE mission_settings SET streak_bonus_tokens = -1").update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void keepsTheVersionsAppendOnlyButAcceptsANewOne() {
            assertThatThrownBy(() -> jdbcClient.sql("UPDATE mission_settings_version SET daily_cap_tokens = 9").update())
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbcClient.sql("DELETE FROM mission_settings_version").update())
                    .isInstanceOf(DataAccessException.class);

            inRolledBackTransaction(() -> {
                jdbcClient.sql("""
                                INSERT INTO mission_settings_version (version, daily_cap_tokens, streak_goal_days,
                                                                      streak_bonus_tokens, effective_from)
                                VALUES (2, 6, 7, 15, DATE '2026-12-20')
                                """)
                        .update();
                assertThat(scalar(Long.class, "SELECT count(*) FROM mission_settings_version")).isEqualTo(2);
            });
            assertThat(scalar(Long.class, "SELECT count(*) FROM mission_settings_version")).isEqualTo(1);
        }
    }

    @Nested
    class TheDefinitionConstraints {

        @Test
        void rejectsAnUnknownGroupOrABadCode() {
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertDefinition("quiz", "WEEKLY")))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertDefinition("Quiz", "DAILY")))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertDefinition("flip", "DAILY")))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        void rejectsAVersionWithoutAMissionOrWithBadNumbers() {
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertVersion("ghost", 1, "DAILY", 2, null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertVersion("flip", 2, "DAILY", 0, null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertVersion("flip", 2, "DAILY", 2, 0)))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertVersion("flip", 0, "DAILY", 2, null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> inRolledBackTransaction(() -> insertVersion("flip", 1, "DAILY", 2, null)))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        void acceptsANewVersionButNeverChangesOrRemovesAnExistingOne() {
            inRolledBackTransaction(() -> {
                insertVersion("flip", 2, "DAILY", 3, null);
                assertThat(scalar(Long.class, "SELECT count(*) FROM mission_definition_version WHERE mission_code = 'flip'"))
                        .isEqualTo(2);
            });
            assertThat(scalar(Long.class, "SELECT count(*) FROM mission_definition_version WHERE mission_code = 'flip'"))
                    .isEqualTo(1);

            assertThatThrownBy(() -> jdbcClient.sql("UPDATE mission_definition_version SET reward_tokens = 9").update())
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbcClient.sql("DELETE FROM mission_definition_version").update())
                    .isInstanceOf(DataAccessException.class);
            assertThat(scalar(Long.class, "SELECT sum(reward_tokens) FROM mission_definition_version")).isEqualTo(15);
        }

        @Test
        void keepsTheCurrentRowEditable() {
            UUID admin = UUID.randomUUID();
            UUID key = UUID.randomUUID();
            inRolledBackTransaction(() -> {
                int changed = jdbcClient.sql("""
                                UPDATE mission_definition
                                SET enabled = true, revision = revision + 1, last_idempotency_key = :key,
                                    updated_by = :admin, updated_at = now()
                                WHERE code = 'read' AND revision = 1
                                """)
                        .param("key", key)
                        .param("admin", admin)
                        .update();
                assertThat(changed).isEqualTo(1);
            });
            assertThat(scalar(Boolean.class, "SELECT enabled FROM mission_definition WHERE code = 'read'")).isFalse();
        }
    }
}
