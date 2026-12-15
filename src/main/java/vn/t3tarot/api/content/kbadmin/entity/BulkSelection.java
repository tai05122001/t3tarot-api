package vn.t3tarot.api.content.kbadmin.entity;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public record BulkSelection(Set<Long> meaningIds, MeaningFilter filter) {

    public BulkSelection {
        meaningIds = meaningIds == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(meaningIds));
    }

    public static BulkSelection of(Collection<Long> meaningIds, MeaningFilter filter) {
        return new BulkSelection(meaningIds == null ? null : new LinkedHashSet<>(meaningIds), filter);
    }

    public boolean hasIds() {
        return !meaningIds.isEmpty();
    }

    public boolean hasFilter() {
        return filter != null;
    }

    public boolean isExactlyOneMode() {
        return hasIds() != hasFilter();
    }
}
