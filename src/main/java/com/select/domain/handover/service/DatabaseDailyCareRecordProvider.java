package com.select.domain.handover.service;

import com.select.domain.handover.dto.HandoverQuestionRecords;
import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Component
@Profile("!handover-fake")
public class DatabaseDailyCareRecordProvider implements DailyCareRecordProvider {

    private final HandoverStatisticsRepository statisticsRepository;

    public DatabaseDailyCareRecordProvider(HandoverStatisticsRepository statisticsRepository) {
        this.statisticsRepository = statisticsRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public DailyReportFacts findToday(Long babyId, LocalDate date) {
        return statisticsRepository.findDailyFacts(babyId, date);
    }

    @Override
    @Transactional(readOnly = true)
    public HandoverQuestionRecords findTodayWithFeedings(Long babyId, LocalDate date) {
        // 합계와 개별 내역을 함께 요청하면 같은 읽기 트랜잭션에서 조회한다.
        return new HandoverQuestionRecords(statisticsRepository.findDailyFacts(babyId, date),
                statisticsRepository.findFeedings(babyId, date));
    }
}
