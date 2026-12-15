package vn.t3tarot.api.identity.profile.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ProfileContactPolicyTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0912345678|+84912345678",
            "+84 912.345-678|+84912345678",
            "(091) 234 5678|+84912345678",
            "091-234-5678|+84912345678",
            "  0912345678  |+84912345678",
            "+84912345678|+84912345678",
            "+1 (415) 555-0100|+14155550100",
            "+44 20 7946 0958|+442079460958",
            "+12345678|+12345678",
            "+123456789012345|+123456789012345"
    })
    void normalizesVietnameseAndInternationalNumbers(String raw, String expected) {
        assertThat(ProfilePolicy.normalizePhone(raw)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "   ", "0", "091234567", "09123456789", "912345678", "84912345678", "0084912345678", "+0912345678",
            "+1234567", "+1234567890123456", "+84 912 abc 678", "+84912345678x", "0912 345 67a", "++84912345678",
            "tel:0912345678", "０９１２３４５６７８", "09123456\u00A078"
    })
    void rejectsAnythingThatIsNeitherAVietnameseNationalNumberNorE164(String raw) {
        assertThat(ProfilePolicy.normalizePhone(raw)).isEmpty();
    }

    @Test
    void rejectsAnOversizedInputWithoutScanningIt() {
        assertThat(ProfilePolicy.normalizePhone("0".repeat(10_000))).isEmpty();
        assertThat(ProfilePolicy.normalizePhone(" ".repeat(33) + "0912345678")).isEmpty();
    }

    @Test
    void acceptsInputOfExactlyThirtyTwoCharacters() {
        String raw = "0912345678" + " ".repeat(22);

        assertThat(raw).hasSize(32);
        assertThat(ProfilePolicy.normalizePhone(raw)).contains("+84912345678");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1995-08-15", "1900-01-01", "2000-02-29", "2026-12-14", "9999-12-31"})
    void parsesStrictIsoLocalDates(String raw) {
        assertThat(ProfilePolicy.parseBirthDate(raw)).contains(LocalDate.parse(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "1995-8-15", "1995-08-5", "95-08-15", "15/08/1995", "08-15-1995", "1995/08/15", "19950815",
            "1995-02-30", "1999-02-29", "1995-13-01", "1995-00-10", "1995-08-32", "1995-08-15T00:00:00",
            "1995-08-15Z", " 1995-08-15", "1995-08-15 ", "+19995-08-15", "-0001-01-01", "１９９５-０８-１５"
    })
    void rejectsEverythingThatIsNotAStrictIsoLocalDate(String raw) {
        assertThat(ProfilePolicy.parseBirthDate(raw)).isEqualTo(Optional.empty());
    }

    @Test
    void acceptsTheFirstAndTheLastAllowedBirthDate() {
        LocalDate today = LocalDate.of(2026, 12, 14);

        assertThat(ProfilePolicy.isBirthDateInRange(LocalDate.of(1900, 1, 1), today)).isTrue();
        assertThat(ProfilePolicy.isBirthDateInRange(today, today)).isTrue();
        assertThat(ProfilePolicy.isBirthDateInRange(LocalDate.of(1900, 1, 2), today)).isTrue();
    }

    @Test
    void rejectsABirthDateBefore1900OrAfterToday() {
        LocalDate today = LocalDate.of(2026, 12, 14);

        assertThat(ProfilePolicy.isBirthDateInRange(LocalDate.of(1899, 12, 31), today)).isFalse();
        assertThat(ProfilePolicy.isBirthDateInRange(today.plusDays(1), today)).isFalse();
    }
}
