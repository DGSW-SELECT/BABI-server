package com.select.domain.handover.exception;

import com.select.global.exception.ErrorCode;

public class HandoverBriefingRateLimitedException extends RuntimeException {

    private final int retryAfterSeconds;
    private final ErrorCode errorCode;

    public HandoverBriefingRateLimitedException(int retryAfterSeconds) {
        this(retryAfterSeconds, ErrorCode.HANDOVER_BRIEFING_RATE_LIMITED);
    }

    public HandoverBriefingRateLimitedException(int retryAfterSeconds, ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.retryAfterSeconds = retryAfterSeconds;
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public int getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
