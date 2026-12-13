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
        Boolean accepted;
        try {
            accepted = redis.opsForValue().setIfAbsent(
                    key,
                    "1",
                    Duration.ofSeconds(cooldownSeconds)
            );
        } catch (RuntimeException exception) {
            String reason = exception instanceof RedisConnectionFailureException ? "connection_failed" : "command_failed";
            throw unavailable(rateLimitError, reason, exception);
        }
        if (accepted == null) {
            throw unavailable(rateLimitError, "missing_result",
                    new IllegalStateException("Briefing rate limit result unavailable"));
        }
        if (!accepted) {
            throw new HandoverBriefingRateLimitedException(cooldownSeconds, rateLimitError);
        }
    }

    private RuntimeException unavailable(ErrorCode rateLimitError, String reason, RuntimeException cause) {
        if (rateLimitError == ErrorCode.HANDOVER_QUESTION_RATE_LIMITED) {
            log.warn("handover_ai operation=question stage=redis reason={}", reason);
            return new BusinessException(ErrorCode.HANDOVER_QUESTION_UNAVAILABLE);
        }
        return new HandoverBriefingUnavailableException(cause);
    }
}
