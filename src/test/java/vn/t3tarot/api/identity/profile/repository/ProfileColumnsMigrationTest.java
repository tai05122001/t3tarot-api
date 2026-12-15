package vn.t3tarot.api.identity.profile.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import vn.t3tarot.api.ApiIntegrationTest;

class ProfileColumnsMigrationTest extends ApiIntegrationTest {

    private void setPhone(UUID userId, String phone) {
        jdbcClient.sql("UPDATE app_user SET phone_e164 = :phone WHERE id = :id")
                .param("phone", phone)
                .param("id", userId)
                .update();
    }

    private void setBirthDate(UUID userId, LocalDate birthDate) {
        jdbcClient.sql("UPDATE app_user SET birth_date = :birthDate WHERE id = :id")
                .param("birthDate", birthDate)
                .param("id", userId)
                .update();
    }

    private Map<String, Object> columnInfo(String column) {
        return jdbcClient.sql("""
                        SELECT data_type, is_nullable, column_default, character_maximum_length
                        FROM information_schema.columns
                        WHERE table_name = 'app_user' AND column_name = :column
                        """)
                .param("column", column)
                .query()
                .singleRow();
    }

    @Test
    void addsThreeNullableColumnsWithoutDefaults() {
        Map<String, Object> phone = columnInfo("phone_e164");
        Map<String, Object> avatar = columnInfo("avatar_code");
        Map<String, Object> birthDate = columnInfo("birth_date");

        assertThat(phone).containsEntry("data_type", "character varying").containsEntry("character_maximum_length", 16);
        assertThat(avatar).containsEntry("data_type", "character varying").containsEntry("character_maximum_length", 32);
        assertThat(birthDate).containsEntry("data_type", "date");
        for (Map<String, Object> column : List.of(phone, avatar, birthDate)) {
            assertThat(column).containsEntry("is_nullable", "YES");
            assertThat(column.get("column_default")).isNull();
        }
    }

    @Test
    void doesNotAddAZodiacColumn() {
        assertThat(scalar(
                        Integer.class,
                        "SELECT count(*)::int FROM information_schema.columns"
                                + " WHERE table_name = 'app_user' AND column_name LIKE '%zodiac%'"))
                .isZero();
    }

    @Test
    void leavesTheNewColumnsNullForRowsThatDoNotSetThem() {
        UUID userId = createUser("OFF", 14, "ACTIVE");

        Map<String, Object> row = jdbcClient.sql(
                        "SELECT reversal_mode, status, role, phone_e164, avatar_code, birth_date"
                                + " FROM app_user WHERE id = :id")
                .param("id", userId)
                .query()
                .singleRow();

        assertThat(row)
                .containsEntry("reversal_mode", "OFF")
                .containsEntry("status", "ACTIVE")
                .containsEntry("role", "USER")
                .containsEntry("phone_e164", null)
                .containsEntry("avatar_code", null)
                .containsEntry("birth_date", null);
    }

    @Test
    void namesTheTwoCheckConstraints() {
        List<String> names = jdbcClient.sql("SELECT conname FROM pg_constraint WHERE conrelid = 'app_user'::regclass")
                .query(String.class)
                .list();

        assertThat(names).contains("ck_app_user_phone_e164", "ck_app_user_birth_date");
    }

    @ParameterizedTest
    @ValueSource(strings = {"+84912345678", "+12345678", "+123456789012345", "+14155550100"})
    void acceptsAPhoneInE164(String phone) {
        UUID userId = createUser();

        setPhone(userId, phone);

        assertThat(scalar(String.class, "SELECT phone_e164 FROM app_user WHERE id = ?", userId)).isEqualTo(phone);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0912345678", "84912345678", "+0123456789", "+1234567", "+1234567890123456", "+84 912345678", "+84912345678a",
            "", "+"
    })
    void rejectsAPhoneThatIsNotE164(String phone) {
        UUID userId = createUser();

        assertThatThrownBy(() -> setPhone(userId, phone)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void doesNotRequirePhonesToBeUnique() {
        UUID userA = createUser();
        UUID userB = createUser();

        setPhone(userA, "+84900000301");
        setPhone(userB, "+84900000301");

        assertThat(scalar(Integer.class, "SELECT count(*)::int FROM app_user WHERE phone_e164 = '+84900000301'"))
                .isEqualTo(2);
    }

    @Test
    void acceptsABirthDateFrom1900AndRejectsEarlierOnes() {
        UUID userId = createUser();

        setBirthDate(userId, LocalDate.of(1900, 1, 1));
        assertThat(scalar(LocalDate.class, "SELECT birth_date FROM app_user WHERE id = ?", userId))
                .isEqualTo(LocalDate.of(1900, 1, 1));

        assertThatThrownBy(() -> setBirthDate(userId, LocalDate.of(1899, 12, 31)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsAnAvatarCodeLongerThan32Characters() {
        UUID userId = createUser();

        assertThatThrownBy(() -> jdbcClient.sql("UPDATE app_user SET avatar_code = :code WHERE id = :id")
                        .param("code", "A".repeat(33))
                        .param("id", userId)
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
