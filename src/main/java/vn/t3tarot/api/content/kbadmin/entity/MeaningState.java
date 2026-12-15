package vn.t3tarot.api.content.kbadmin.entity;

import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

public record MeaningState(long id, int cardId, MeaningStatus status) {
}
