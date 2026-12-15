package vn.t3tarot.api.interpretation.shared.enumeration;

import org.springframework.http.HttpStatus;
import vn.t3tarot.api.common.constant.ErrorCode;

public enum InterpretationErrorCode implements ErrorCode {

    LLM_PROVIDER_NOT_FOUND("error.llm_provider.not_found", HttpStatus.NOT_FOUND),
    LLM_PROVIDER_REVISION_CONFLICT("error.llm_provider.revision_conflict", HttpStatus.CONFLICT),
    LLM_PROVIDER_KEY_NOT_PRESENT("error.llm_provider.key_not_present", HttpStatus.UNPROCESSABLE_CONTENT),
    LLM_PROVIDER_TIMEOUT_OUT_OF_RANGE("error.llm_provider.timeout_out_of_range", HttpStatus.UNPROCESSABLE_CONTENT),
    LLM_PROVIDER_MAX_OUTPUT_OUT_OF_RANGE(
            "error.llm_provider.max_output_out_of_range", HttpStatus.UNPROCESSABLE_CONTENT);

    private final String code;
    private final HttpStatus httpStatus;

    InterpretationErrorCode(String code, HttpStatus httpStatus) {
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
