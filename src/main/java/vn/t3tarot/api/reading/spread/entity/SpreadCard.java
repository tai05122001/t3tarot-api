package vn.t3tarot.api.reading.spread.entity;

import vn.t3tarot.api.reading.history.enumeration.CardPosition;

public record SpreadCard(int positionIndex, CardPosition position, int cardId, boolean isReversed, int pickedIndex) {
}
