package vn.t3tarot.api.reading.dailycard.entity;

import vn.t3tarot.api.reading.dailycard.dto.response.DailyCardResponse;

public record DailyCardDraw(DailyCardResponse response, boolean isCreated) {
}
