package vn.t3tarot.api.identity.profile.policy;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

public final class ProfilePolicy {

    public static final int DISPLAY_NAME_MAX_LENGTH = 40;
    public static final String DISPLAY_NAME_FORBIDDEN_CHARS_REGEX = "[^\\p{Cc}\\p{Zl}\\p{Zp}]*";
    public static final String PHONE_E164_REGEX = "^\\+[1-9][0-9]{7,14}$";
    public static final String AVATAR_CODE_REGEX = "^[A-Za-z0-9_-]{1,32}$";
    public static final LocalDate MIN_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    private static final int PHONE_RAW_MAX_LENGTH = 32;
    private static final String VIETNAM_COUNTRY_PREFIX = "+84";
    private static final Pattern PHONE_SEPARATORS = Pattern.compile("[\\s.\\-()]");
    private static final Pattern PHONE_E164 = Pattern.compile(PHONE_E164_REGEX);
    private static final Pattern VIETNAM_LOCAL_PHONE = Pattern.compile("^0[0-9]{9}$");
    private static final Pattern ISO_DATE = Pattern.compile("^[0-9]{4}-[0-9]{2}-[0-9]{2}$");
    private static final Set<ReversalMode> SELECTABLE_REVERSAL_MODES = Set.of(ReversalMode.OFF, ReversalMode.BLOCKED);

    private ProfilePolicy() {
    }

    public static boolean isSelectable(ReversalMode reversalMode) {
        return SELECTABLE_REVERSAL_MODES.contains(reversalMode);
    }

    public static Optional<String> normalizePhone(String raw) {
        if (raw.length() > PHONE_RAW_MAX_LENGTH) {
            return Optional.empty();
        }
        String compact = PHONE_SEPARATORS.matcher(raw).replaceAll("");
        if (VIETNAM_LOCAL_PHONE.matcher(compact).matches()) {
            return Optional.of(VIETNAM_COUNTRY_PREFIX + compact.substring(1));
        }
        return PHONE_E164.matcher(compact).matches() ? Optional.of(compact) : Optional.empty();
    }

    public static Optional<LocalDate> parseBirthDate(String raw) {
        if (!ISO_DATE.matcher(raw).matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(raw));
        } catch (DateTimeParseException ex) {
            return Optional.empty();
        }
    }

    public static boolean isBirthDateInRange(LocalDate birthDate, LocalDate today) {
        return !birthDate.isBefore(MIN_BIRTH_DATE) && !birthDate.isAfter(today);
    }
}
