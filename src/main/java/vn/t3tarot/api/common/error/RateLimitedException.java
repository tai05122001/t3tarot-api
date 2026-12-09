package vn.t3tarot.api.common.error;

import vn.t3tarot.api.common.constant.CommonErrorCode;

public class RateLimitedException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitedException(long retryAfterSeconds) {
        super(CommonErrorCode.RATE_LIMITED);
        this.retryAfterSeconds = Math.max(retryAfterSeconds, 1);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
