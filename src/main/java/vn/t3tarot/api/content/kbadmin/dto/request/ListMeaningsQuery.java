package vn.t3tarot.api.content.kbadmin.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;

public record ListMeaningsQuery(
        MeaningStatus status,
        MeaningTopic topic,
        CardOrientation orientation,
        @Min(0) @Max(77) Integer cardId) {

    public MeaningFilter toFilter() {
        return new MeaningFilter(status, topic, orientation, cardId);
    }
}
