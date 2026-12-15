package vn.t3tarot.api.reading.spread.entity;

import vn.t3tarot.api.reading.spread.dto.response.SpreadReadingResponse;

public record SpreadReadingResult(SpreadReadingResponse response, boolean isCreated) {
}
