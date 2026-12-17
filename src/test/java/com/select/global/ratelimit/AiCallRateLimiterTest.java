package com.select.global.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class AiCallRateLimiterTest {

    @Test
    void spacesConcurrentCallsByAtLeastOneSecond() throws Exception {
        AiCallRateLimiter rateLimiter = new AiCallRateLimiter();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> acquireAt(ready, start, rateLimiter));
            var second = executor.submit(() -> acquireAt(ready, start, rateLimiter));

            assertThat(ready.await(1, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            long firstCall = first.get(3, TimeUnit.SECONDS);
            long secondCall = second.get(3, TimeUnit.SECONDS);

            assertThat(Math.abs(firstCall - secondCall))
                    .isGreaterThanOrEqualTo(Duration.ofMillis(900).toNanos());
        } finally {
            executor.shutdownNow();
        }
    }

    private long acquireAt(CountDownLatch ready, CountDownLatch start, AiCallRateLimiter rateLimiter)
            throws InterruptedException {
        ready.countDown();
        start.await();
        rateLimiter.acquire();
        return System.nanoTime();
    }
}
