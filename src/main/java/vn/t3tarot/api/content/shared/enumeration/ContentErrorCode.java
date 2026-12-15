package vn.t3tarot.api.content.shared.enumeration;

import org.springframework.http.HttpStatus;
import vn.t3tarot.api.common.constant.ErrorCode;

public enum ContentErrorCode implements ErrorCode {

    CONTENT_VERSION_NOT_EDITABLE("error.content_version.not_editable", HttpStatus.CONFLICT),
    CONTENT_VERSION_INCOMPLETE("error.content_version.incomplete", HttpStatus.CONFLICT),
    CONTENT_VERSION_ACTIVATION_CONFLICT("error.content_version.activation_conflict", HttpStatus.CONFLICT),
    CONTENT_VERSION_INVALID_TRANSITION("error.content_version.invalid_transition", HttpStatus.CONFLICT),
    CARD_MEANING_INVALID_TRANSITION("error.card_meaning.invalid_transition", HttpStatus.CONFLICT),
    CARD_MEANING_REVIEW_NOTE_REQUIRED("error.card_meaning.review_note_required", HttpStatus.UNPROCESSABLE_CONTENT),
    CARD_MEANING_REQUIRES_INDIVIDUAL_REVIEW(
            "error.card_meaning.requires_individual_review", HttpStatus.UNPROCESSABLE_CONTENT);

    private final String code;
    private final HttpStatus httpStatus;

    ContentErrorCode(String code, HttpStatus httpStatus) {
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
