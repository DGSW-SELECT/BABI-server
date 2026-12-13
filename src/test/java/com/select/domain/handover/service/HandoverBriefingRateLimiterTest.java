package com.select.domain.handover.service;

import com.select.domain.handover.exception.HandoverBriefingRateLimitedException;
import com.select.domain.handover.exception.HandoverBriefingUnavailableException;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class HandoverBriefingRateLimiterTest {

    private ValueOperations<String, String> values;
    private HandoverBriefingRateLimiter limiter;
    private static final String KEY = "handover:generate:cooldown:2";
    private static final Duration COOLDOWN = Duration.ofSeconds(60);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        limiter = new HandoverBriefingRateLimiter(redis, 60);
    }

    @Test
    void rejectsRepeatAndAllowsAfterReservationExpires() {
        when(values.setIfAbsent(KEY, "1", COOLDOWN)).thenReturn(true, false, true);
        assertDoesNotThrow(() -> limiter.check(2L));
        assertEquals(60, assertThrows(HandoverBriefingRateLimitedException.class,
                () -> limiter.check(2L)).getRetryAfterSeconds());
        assertDoesNotThrow(() -> limiter.check(2L));
        verify(values, times(3)).setIfAbsent(KEY, "1", COOLDOWN);
    }

    @Test
    void differentBabiesUseSeparateReservations() {
        when(values.setIfAbsent(KEY, "1", COOLDOWN)).thenReturn(false);
        when(values.setIfAbsent("handover:generate:cooldown:3", "1", COOLDOWN)).thenReturn(true);
        assertThrows(HandoverBriefingRateLimitedException.class, () -> limiter.check(2L));
        assertDoesNotThrow(() -> limiter.check(3L));
    }

    @Test
    void redisFailureAndMissingResultFailClosed() {
        when(values.setIfAbsent(KEY, "1", COOLDOWN))
                .thenThrow(new IllegalStateException("redis unavailable"))
                .thenReturn(null);
        assertThrows(HandoverBriefingUnavailableException.class, () -> limiter.check(2L));
        assertThrows(HandoverBriefingUnavailableException.class, () -> limiter.check(2L));
    }

    @Test
    void questionsHaveASeparateCooldownPerGuardianAndBaby(CapturedOutput output) {
        when(values.setIfAbsent("handover:question:cooldown:2:10", "1", COOLDOWN)).thenReturn(true, false);
        when(values.setIfAbsent("handover:question:cooldown:2:11", "1", COOLDOWN)).thenReturn(true);
        when(values.setIfAbsent("handover:question:cooldown:3:10", "1", COOLDOWN)).thenReturn(true);
        when(values.setIfAbsent(KEY, "1", COOLDOWN)).thenReturn(true);

        limiter.checkQuestion(2L, 10L);
        var rejected = assertThrows(HandoverBriefingRateLimitedException.class, () -> limiter.checkQuestion(2L, 10L));
        assertEquals(ErrorCode.HANDOVER_QUESTION_RATE_LIMITED, rejected.getErrorCode());
        assertEquals(60, rejected.getRetryAfterSeconds());
        limiter.checkQuestion(2L, 11L);
        limiter.checkQuestion(3L, 10L);
        limiter.check(2L);
        assertFalse(output.getAll().contains("handover_ai"));
    }

    @Test
    void questionLogsOnlyOneSafeReasonPerFailedReservation(CapturedOutput output) {
        String privateKey = "handover:question:cooldown:2:10";
        when(values.setIfAbsent(privateKey, "1", COOLDOWN))
                .thenThrow(new RedisConnectionFailureException("private-redis-address"))
                .thenThrow(new IllegalStateException("private-command-details"))
                .thenReturn(null);

        var expectedReasons = List.of("connection_failed", "command_failed", "missing_result");
        for (String reason : expectedReasons) {
            var error = assertThrows(BusinessException.class, () -> limiter.checkQuestion(2L, 10L));
            assertEquals(ErrorCode.HANDOVER_QUESTION_UNAVAILABLE, error.getErrorCode());
            assertTrue(output.getAll().contains("handover_ai operation=question stage=redis reason=" + reason));
        }
        assertEquals(expectedReasons.size(), output.getAll().lines().filter(line -> line.contains("handover_ai")).count());
        assertFalse(output.getAll().contains(privateKey));
        assertFalse(output.getAll().contains("private-redis-address"));
        assertFalse(output.getAll().contains("private-command-details"));
    }

    @Test
    void nonPositiveCooldownIsRejected() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        assertThrows(IllegalArgumentException.class, () -> new HandoverBriefingRateLimiter(redis, 0));
        assertThrows(IllegalArgumentException.class, () -> new HandoverBriefingRateLimiter(redis, -1));
    }
}
