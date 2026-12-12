package com.select.domain.user.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "babi.account-purge.enabled", havingValue = "true")
public class AccountPurgeSchedule {

    private final AccountPurgeService purge;

    public AccountPurgeSchedule(AccountPurgeService purge) {
        this.purge = purge;
    }

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    public void purgeExpired() {
        // Account withdrawal and membership removal use the server's local time.
        purge.purgeExpired(LocalDateTime.now());
    }
}
