package vn.t3tarot.api.identity.profile.policy;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import vn.t3tarot.api.identity.profile.enumeration.ZodiacSign;

public final class ZodiacPolicy {

    private static final List<Start> STARTS = List.of(
            new Start(MonthDay.of(1, 20), ZodiacSign.AQUARIUS),
            new Start(MonthDay.of(2, 19), ZodiacSign.PISCES),
            new Start(MonthDay.of(3, 21), ZodiacSign.ARIES),
            new Start(MonthDay.of(4, 20), ZodiacSign.TAURUS),
            new Start(MonthDay.of(5, 21), ZodiacSign.GEMINI),
            new Start(MonthDay.of(6, 21), ZodiacSign.CANCER),
            new Start(MonthDay.of(7, 23), ZodiacSign.LEO),
            new Start(MonthDay.of(8, 23), ZodiacSign.VIRGO),
            new Start(MonthDay.of(9, 23), ZodiacSign.LIBRA),
            new Start(MonthDay.of(10, 23), ZodiacSign.SCORPIO),
            new Start(MonthDay.of(11, 22), ZodiacSign.SAGITTARIUS),
            new Start(MonthDay.of(12, 22), ZodiacSign.CAPRICORN));

    private ZodiacPolicy() {
    }

    public static ZodiacSign signOf(LocalDate birthDate) {
        MonthDay day = MonthDay.from(birthDate);
        ZodiacSign sign = ZodiacSign.CAPRICORN;
        for (Start start : STARTS) {
            if (day.isBefore(start.firstDay())) {
                break;
            }
            sign = start.sign();
        }
        return sign;
    }

    private record Start(MonthDay firstDay, ZodiacSign sign) {
    }
}
