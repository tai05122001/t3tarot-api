package vn.t3tarot.api.content.kbadmin.entity;

import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

public record MissingSegment(int cardId, CardOrientation orientation, MeaningTopic topic, MeaningStatus status) {
}
