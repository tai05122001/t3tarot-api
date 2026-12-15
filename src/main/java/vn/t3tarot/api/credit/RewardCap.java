package vn.t3tarot.api.credit;

import java.time.LocalDate;
import java.util.Objects;

public record RewardCap(boolean applies, LocalDate date, long limit) {

    private static final RewardCap NONE = new RewardCap(false, null, 0);

    public RewardCap {
        if (applies) {
            Objects.requireNonNull(date, "date");
            if (limit < 1) {
                throw new IllegalArgumentException("limit must be positive");
            }
        }
    }

    public static RewardCap none() {
        return NONE;
    }

    public static RewardCap of(LocalDate date, long limit) {
        return new RewardCap(true, date, limit);
    }
}
