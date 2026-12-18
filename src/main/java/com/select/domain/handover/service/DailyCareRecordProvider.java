package com.select.domain.handover.service;

import com.select.domain.handover.dto.HandoverCareDetails;
import com.select.domain.handover.dto.HandoverQuestionRecords;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import com.select.domain.report.dto.response.DailyReportFacts;

import java.time.LocalDate;
import java.util.List;

public interface DailyCareRecordProvider {

    HandoverCareDetails findDetails(Long babyId, LocalDate date, List<Focus> topics);

    DailyReportFacts findToday(Long babyId, LocalDate date);

    HandoverQuestionRecords findTodayWithFeedings(Long babyId, LocalDate date);
}
