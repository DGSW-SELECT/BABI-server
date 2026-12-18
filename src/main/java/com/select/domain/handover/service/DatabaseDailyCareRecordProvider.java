package com.select.domain.handover.service;

import com.select.domain.handover.dto.HandoverQuestionRecords;
import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Component
@Profile("!handover-fake")
public class DatabaseDailyCareRecordProvider implements DailyCareRecordProvider {

    private final HandoverStatisticsRepository statisticsRepository;

    public DatabaseDailyCareRecordProvider(HandoverStatisticsRepository statisticsRepository) {
        this.statisticsRepository = statisticsRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public HandoverQuestionRecords findWithDetails(Long babyId, LocalDate date, List<Focus> topics) {
        // 질문 도중 기록이 변경돼도 목록과 합계가 일치하도록 한 트랜잭션에서 조회한다.
        return new HandoverQuestionRecords(statisticsRepository.findDailyFacts(babyId, date),
                topics.contains(Focus.FEEDING_DETAILS) ? statisticsRepository.findFeedings(babyId, date) : List.of(),
                topics.contains(Focus.TEMP_DETAILS) ? statisticsRepository.findTemperatures(babyId, date) : List.of(),
                topics.contains(Focus.SLEEP_DETAILS) ? statisticsRepository.findSleeps(babyId, date) : List.of(),
                topics.contains(Focus.CRY_DETAILS) ? statisticsRepository.findCries(babyId, date) : List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public DailyReportFacts findToday(Long babyId, LocalDate date) {
        return statisticsRepository.findDailyFacts(babyId, date);
    }
}
