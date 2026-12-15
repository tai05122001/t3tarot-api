package vn.t3tarot.api.credit.shared.enumeration;

import org.springframework.http.HttpStatus;
import vn.t3tarot.api.common.constant.ErrorCode;

public enum CreditErrorCode implements ErrorCode {

    INSUFFICIENT_BALANCE("error.credit.insufficient_balance", HttpStatus.PAYMENT_REQUIRED),
    QUESTION_LIMIT_OUT_OF_RANGE("error.credit.question_limit_out_of_range", HttpStatus.BAD_REQUEST);

    private final String code;
    private final HttpStatus httpStatus;

    CreditErrorCode(String code, HttpStatus httpStatus) {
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
