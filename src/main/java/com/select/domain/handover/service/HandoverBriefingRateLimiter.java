package com.select.domain.handover.service;

import com.select.domain.handover.exception.HandoverBriefingRateLimitedException;
import com.select.domain.handover.exception.HandoverBriefingUnavailableException;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class HandoverBriefingRateLimiter {

    private final StringRedisTemplate redis;
    private final int cooldownSeconds;

    public HandoverBriefingRateLimiter(
            StringRedisTemplate redis,
            @Value("${BABI_HANDOVER_COOLDOWN_SECONDS:60}") int cooldownSeconds
    ) {
        if (cooldownSeconds <= 0) {
            throw new IllegalArgumentException("Briefing cooldown must be positive");
        }
        this.redis = redis;
        this.cooldownSeconds = cooldownSeconds;
    }

    public void check(Long babyId) {
        reserve("handover:generate:cooldown:" + babyId, ErrorCode.HANDOVER_BRIEFING_RATE_LIMITED);
    }

    public void checkQuestion(Long babyId, Long userId) {
        reserve("handover:question:cooldown:" + babyId + ":" + userId, ErrorCode.HANDOVER_QUESTION_RATE_LIMITED);
    }

    private void reserve(String key, ErrorCode rateLimitError) {
        Long remainingMillis;
        try {
            Boolean accepted = redis.opsForValue().setIfAbsent(
                    key,
                    "1",
                    Duration.ofSeconds(cooldownSeconds)
            );
            if (Boolean.TRUE.equals(accepted)) {
                return;
            }
            remainingMillis = accepted == null ? null : redis.getExpire(key, TimeUnit.MILLISECONDS);
        } catch (RuntimeException exception) {
            String reason = exception instanceof RedisConnectionFailureException ? "connection_failed" : "command_failed";
            throw unavailable(rateLimitError, reason, exception);
        }
        if (remainingMillis == null) {
            throw unavailable(rateLimitError, "missing_result",
                    new IllegalStateException("Briefing rate limit result unavailable"));
        }
        // SET NX 거절 직후 만료된 키(-2)는 1초 후 재시도한다. 만료 설정이 없는 키(-1)는 장애다.
        if (remainingMillis < 0 && remainingMillis != -2) {
            throw unavailable(rateLimitError, "invalid_ttl",
                    new IllegalStateException("Briefing cooldown has no expiry"));
        }
        int retryAfterSeconds = Math.clamp(Math.ceilDiv(remainingMillis, 1000L), 1, Integer.MAX_VALUE);
        throw new HandoverBriefingRateLimitedException(retryAfterSeconds, rateLimitError);
    }

    private RuntimeException unavailable(ErrorCode rateLimitError, String reason, RuntimeException cause) {
        if (rateLimitError == ErrorCode.HANDOVER_QUESTION_RATE_LIMITED) {
            log.warn("handover_ai operation=question stage=redis reason={}", reason);
            return new BusinessException(ErrorCode.HANDOVER_QUESTION_UNAVAILABLE);
        }
        return new HandoverBriefingUnavailableException(cause);
    }
}
