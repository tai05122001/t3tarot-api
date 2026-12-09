package vn.t3tarot.api.content.kbadmin.entity;

import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

public record MeaningFilter(MeaningStatus status, MeaningTopic topic, CardOrientation orientation, Integer cardId) {

    public MeaningFilter withStatus(MeaningStatus newStatus) {
        return new MeaningFilter(newStatus, topic, orientation, cardId);
    }

    public MeaningFilter withoutStatus() {
        return withStatus(null);
    }
}
