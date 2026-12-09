package vn.t3tarot.api.content.kbadmin.entity;

import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;

public record MeaningRef(long id, int cardId, CardOrientation orientation, MeaningTopic topic) {
}
