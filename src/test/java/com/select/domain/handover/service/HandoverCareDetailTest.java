package com.select.domain.handover.service;

import com.select.domain.handover.dto.HandoverQuestionRecords;
import com.select.domain.handover.dto.HandoverQuestionRecords.Sleep;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandoverCareDetailTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            체온기록을 각각 보여줘 | TEMP_DETAILS
            오늘 아기의 체온 기록 하나씩 보여주세요 | TEMP_DETAILS
            오늘 체온 기록들을 한 건씩 알려줘 | TEMP_DETAILS
            온도 내역을 개별로 보여줘 | TEMP_DETAILS
            각각의 체온 기록을 보여줘 | TEMP_DETAILS
            수면 기록을 한 번씩 보여줄래? | SLEEP_DETAILS
            오늘 수면 내역을 한 건씩 보여줘 | SLEEP_DETAILS
            잠 기록을 시간순으로 보여 줘 | SLEEP_DETAILS
            울음소리 기록을 시간순으로 보여줘 | CRY_DETAILS
            울음 기록별로 알려줘 | CRY_DETAILS
            울음 내역을 따로따로 알려주세요 | CRY_DETAILS
            체온 기록 보여줘 | TEMPERATURE
            평균 체온 알려줘 | TEMP_AVERAGE
            수면 시간 알려줘 | SLEEP_DURATION
            울음 몇 번 있었어? | CRYING
            """)
    void distinguishesIndividualRecordsFromTotals(String question, Focus expected) {
        assertEquals(List.of(expected), HandoverQuestionFocus.topicsFrom(question).orElseThrow());
    }

    @Test
    void keepsRequestedOrderAcrossMultipleCategories() {
        assertEquals(List.of(Focus.TEMP_DETAILS, Focus.SLEEP_DETAILS, Focus.CRY_DETAILS),
                HandoverQuestionFocus.topicsFrom("체온 수면 울음 기록을 각각 보여줘").orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "어제 체온 기록을 각각 보여줘", "수면 내역 한 건씩, 지난주 울음 기록",
            "체온 기록을 각각 보여주고 치료 방법도 알려줘", "울음 기록을 각각 보여주고 보호자 메모 알려줘",
            "수면 기록 하나씩, 보호자 이름 알려줘", "울음 녹음 파일을 각각 보여줘"
    })
    void rejectsUnsupportedConditionsInTheSameRequest(String question) {
        assertTrue(HandoverQuestionFocus.topicsFrom(question).isEmpty());
    }

    @Test
    void showsShortSleepAndOnlyThePartBeforeMidnight() {
        LocalDate day = LocalDate.of(2026, 12, 18);
        var sleeps = List.of(new Sleep(day.atTime(7, 0), day.atTime(7, 0)),
                new Sleep(day.atTime(9, 0), day.atTime(9, 0, 35)),
                new Sleep(day.atTime(23, 45), day.plusDays(1).atTime(1, 0)));
        var facts = new DailyReportFacts(day, 0, 0, 0, 3, 0, 15, 0, null, null, null, 0, 0);
        var details = new HandoverQuestionRecords(facts, List.of(), List.of(), sleeps, List.of());
        assertEquals("""
                오늘 수면 기록 3건
                1. 07:00~07:00 · 0분
                2. 09:00~09:00 · 1분 미만
                3. 23:45~24:00 · 15분 (오늘 구간)""",
                HandoverCareDetailAnswer.format(Focus.SLEEP_DETAILS, details));
    }
}
