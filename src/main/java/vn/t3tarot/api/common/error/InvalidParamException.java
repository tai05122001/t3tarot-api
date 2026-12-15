package vn.t3tarot.api.common.error;

import java.util.List;
import vn.t3tarot.api.common.constant.CommonErrorCode;

public class InvalidParamException extends ApiException {

    private final transient List<FieldViolation> violations;

    public InvalidParamException(List<FieldViolation> violations) {
        super(CommonErrorCode.INVALID_PARAM);
        this.violations = List.copyOf(violations);
    }

    public List<FieldViolation> getViolations() {
        return violations;
    }
}
