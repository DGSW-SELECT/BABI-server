package com.select.domain.handover.service;

import com.select.domain.handover.exception.HandoverBriefingRateLimitedException;
import com.select.domain.handover.exception.HandoverBriefingUnavailableException;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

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
        try {
            reserve("handover:question:cooldown:" + babyId + ":" + userId, ErrorCode.HANDOVER_QUESTION_RATE_LIMITED);
        } catch (HandoverBriefingUnavailableException exception) {
            throw new BusinessException(ErrorCode.HANDOVER_QUESTION_UNAVAILABLE);
        }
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
            throw new HandoverBriefingUnavailableException(exception);
        }
        if (accepted == null) {
            throw new HandoverBriefingUnavailableException(
                    new IllegalStateException("Briefing rate limit result unavailable"));
        }
        if (!accepted) {
            throw new HandoverBriefingRateLimitedException(cooldownSeconds, rateLimitError);
        }
    }
}
