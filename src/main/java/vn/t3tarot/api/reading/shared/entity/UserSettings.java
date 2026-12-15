package vn.t3tarot.api.reading.shared.entity;

import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

public record UserSettings(ReversalMode reversalMode, int questionRetentionDays) {
}
