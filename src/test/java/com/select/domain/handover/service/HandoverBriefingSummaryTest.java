package com.select.domain.handover.service;

import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HandoverBriefingSummaryTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 14);

    @Test
    void showsSeparateLabelsEvenIfOnlyDiapersWereRecorded() {
        var facts = new DailyReportFacts(DATE, 0, 0, 0, 0, 0, 0, 0, null, null, null, 1, 0);
        assertEquals("""
                울음: 기록 없음
                수면: 기록 없음
                체온: 기록 없음
                수유: 기록 없음
                기저귀: 1회""", HandoverBriefingSummary.cardLines(facts));
    }

    @Test
    void distinguishesPartialMeasurementsAndOngoingSleep() {
        var facts = new DailyReportFacts(DATE, 3, 2, 180, 2, 1, 95, 2, 36.65, 36.5, 36.8, 4, 1);
        assertEquals("""
                울음: 1회
                수면: 완료 2회 · 1시간 35분 · 진행 중 1건
                체온: 2회 · 평균 36.7°C · 최저 36.5°C · 최고 36.8°C
                수유: 3회 중 2회 측정 · 측정 합계 180mL
                기저귀: 4회""", HandoverBriefingSummary.cardLines(facts));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            0 | 수유: 1회 · 수유량 미기록
            1 | 수유: 1회 · 총 0mL
            """)
    void distinguishesMissingAmountFromMeasuredZero(int measured, String expected) {
        var facts = new DailyReportFacts(DATE, 1, measured, 0, 0, 0, 0, 0, null, null, null, 0, 0);
        assertEquals(expected, HandoverBriefingSummary.cardLines(facts).lines()
                .filter(line -> line.startsWith("수유:")).findFirst().orElseThrow());
    }
}
