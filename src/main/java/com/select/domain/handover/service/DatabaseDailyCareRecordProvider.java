package com.select.domain.handover.service;

import com.select.domain.care.entity.FeedingType;
import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@Profile("!handover-fake")
public class DatabaseDailyCareRecordProvider implements DailyCareRecordProvider {

    private final HandoverStatisticsRepository handoverStatistics;
    private final Clock clock;

    public DatabaseDailyCareRecordProvider(
            HandoverStatisticsRepository handoverStatistics,
            Clock clock
    ) {
        this.handoverStatistics = handoverStatistics;
        this.clock = clock.withZone(ZoneId.of("Asia/Seoul"));
    }

    @Override
    @Transactional(readOnly = true)
    public DailyReportFacts findToday(Long babyId, LocalDate date) {
        return handoverStatistics.findDailyFacts(babyId, date, LocalDateTime.now(clock));
    }

    @Override
    public DailyReportFacts findFeeding(Long babyId, LocalDate date, FeedingType type) {
        return handoverStatistics.findFeeding(babyId, date, type);
    }
}
