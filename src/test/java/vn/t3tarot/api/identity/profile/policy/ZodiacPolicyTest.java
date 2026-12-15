package vn.t3tarot.api.identity.profile.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.t3tarot.api.identity.profile.enumeration.ZodiacSign;

class ZodiacPolicyTest {

    @ParameterizedTest
    @CsvSource({
            "2001-03-21, ARIES",
            "2001-04-19, ARIES",
            "2001-04-20, TAURUS",
            "2001-05-20, TAURUS",
            "2001-05-21, GEMINI",
            "2001-06-20, GEMINI",
            "2001-06-21, CANCER",
            "2001-07-22, CANCER",
            "2001-07-23, LEO",
            "2001-08-22, LEO",
            "2001-08-23, VIRGO",
            "2001-09-22, VIRGO",
            "2001-09-23, LIBRA",
            "2001-10-22, LIBRA",
            "2001-10-23, SCORPIO",
            "2001-11-21, SCORPIO",
            "2001-11-22, SAGITTARIUS",
            "2001-12-21, SAGITTARIUS",
            "2001-12-22, CAPRICORN",
            "2001-01-19, CAPRICORN",
            "2001-01-20, AQUARIUS",
            "2001-02-18, AQUARIUS",
            "2001-02-19, PISCES",
            "2001-03-20, PISCES"
    })
    void mapsEveryBoundaryDayToItsSign(String date, ZodiacSign expected) {
        assertThat(ZodiacPolicy.signOf(LocalDate.parse(date))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"2000-02-29", "2024-02-29", "1900-02-28"})
    void putsTheLeapDayInPisces(String date) {
        assertThat(ZodiacPolicy.signOf(LocalDate.parse(date))).isEqualTo(ZodiacSign.PISCES);
    }

    @ParameterizedTest
    @CsvSource({"1999-12-31, CAPRICORN", "2000-01-01, CAPRICORN", "1900-01-01, CAPRICORN", "2026-12-14, SAGITTARIUS"})
    void keepsCapricornAcrossTheTurnOfTheYear(String date, ZodiacSign expected) {
        assertThat(ZodiacPolicy.signOf(LocalDate.parse(date))).isEqualTo(expected);
    }

    @Test
    void givesTheSameSignForTheSameDayInAnyYear() {
        for (LocalDate day = LocalDate.of(2001, 1, 1); day.getYear() == 2001; day = day.plusDays(1)) {
            ZodiacSign sign = ZodiacPolicy.signOf(day);
            assertThat(ZodiacPolicy.signOf(day.withYear(1900))).isEqualTo(sign);
            assertThat(ZodiacPolicy.signOf(day.withYear(2026))).isEqualTo(sign);
        }
    }

    @Test
    void walksThroughTwelveSignsInOneYear() {
        List<ZodiacSign> changes = new ArrayList<>();
        ZodiacSign previous = null;
        for (LocalDate day = LocalDate.of(2001, 1, 1); day.getYear() == 2001; day = day.plusDays(1)) {
            ZodiacSign sign = ZodiacPolicy.signOf(day);
            if (sign != previous) {
                changes.add(sign);
                previous = sign;
            }
        }

        assertThat(changes)
                .containsExactly(
                        ZodiacSign.CAPRICORN,
                        ZodiacSign.AQUARIUS,
                        ZodiacSign.PISCES,
                        ZodiacSign.ARIES,
                        ZodiacSign.TAURUS,
                        ZodiacSign.GEMINI,
                        ZodiacSign.CANCER,
                        ZodiacSign.LEO,
                        ZodiacSign.VIRGO,
                        ZodiacSign.LIBRA,
                        ZodiacSign.SCORPIO,
                        ZodiacSign.SAGITTARIUS,
                        ZodiacSign.CAPRICORN);
    }
}
