package vn.t3tarot.api.reading.shared.enumeration;

import org.springframework.http.HttpStatus;
import vn.t3tarot.api.common.constant.ErrorCode;

public enum ReadingErrorCode implements ErrorCode {

    DAILY_CARD_CONTENT_UNAVAILABLE("error.daily_card.content_unavailable", HttpStatus.SERVICE_UNAVAILABLE),
    DAILY_CARD_REVERSAL_MODE_UNSUPPORTED("error.daily_card.reversal_mode_unsupported", HttpStatus.UNPROCESSABLE_CONTENT),
    SPREAD_PICKED_INVALID("error.spread.picked_invalid", HttpStatus.BAD_REQUEST),
    SPREAD_CONTENT_UNAVAILABLE("error.spread.content_unavailable", HttpStatus.SERVICE_UNAVAILABLE),
    SPREAD_REVERSAL_MODE_UNSUPPORTED("error.spread.reversal_mode_unsupported", HttpStatus.UNPROCESSABLE_CONTENT);

    private final String code;
    private final HttpStatus httpStatus;

    ReadingErrorCode(String code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }
}
