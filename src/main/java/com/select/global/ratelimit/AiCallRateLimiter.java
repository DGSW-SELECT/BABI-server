package com.select.global.ratelimit;

import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class AiCallRateLimiter {

    private static final long MIN_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);

    private long nextCallNanos = System.nanoTime();

    public synchronized void acquire() throws InterruptedException {
        long remainingNanos = nextCallNanos - System.nanoTime();
        if (remainingNanos > 0) {
            TimeUnit.NANOSECONDS.sleep(remainingNanos);
        }
        nextCallNanos = System.nanoTime() + MIN_INTERVAL_NANOS;
    }
}
