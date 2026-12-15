package vn.t3tarot.api.reading.spread.entity;

import vn.t3tarot.api.reading.history.enumeration.CardPosition;

public record StoredSpreadCard(
        int positionIndex, CardPosition position, int cardId, boolean isReversed, Integer pickedIndex) {
}
