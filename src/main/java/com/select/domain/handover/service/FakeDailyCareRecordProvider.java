package com.select.domain.handover.service;

import com.select.domain.handover.dto.HandoverQuestionRecords;
import com.select.domain.handover.dto.HandoverQuestionRecords.Feeding;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Component
@Profile("handover-fake")
public class FakeDailyCareRecordProvider implements DailyCareRecordProvider {

    @Override
    public DailyReportFacts findToday(Long babyId, LocalDate date) {
        return new DailyReportFacts(date, 2, 2, 240, 1, 0, 60,
                1, 36.7, 36.7, 36.7, 1, 0);
    }

    @Override
    public HandoverQuestionRecords findTodayWithFeedings(Long babyId, LocalDate date) {
        return new HandoverQuestionRecords(findToday(babyId, date), List.of(
                new Feeding(LocalTime.of(8, 0), "FORMULA", 100),
                new Feeding(LocalTime.of(11, 30), "FORMULA", 140)));
    }
}
