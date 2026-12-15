package com.select.domain.handover.service;

import com.select.domain.handover.exception.HandoverBriefingGenerationException;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HandoverBriefingSummaryTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 14);

    @ParameterizedTest
    @ValueSource(strings = {"수유 ９회", "수유를 두\u200B 번 했습니다.", "수유량 삼백 밀리리터", "기저귀 교체", "체온 기록이 있습니다."})
    void rejectsUnverifiedAmountsAndUnrecordedCategories(String text) {
        var facts = new DailyReportFacts(DATE, 1, 1, 83, 0, 0, 0, 0, null, null, null, 0, 0);
        assertThrows(HandoverBriefingGenerationException.class,
                () -> HandoverBriefingSummary.validateNarrative(text, facts));
    }

    @Test
    void allowsOrdinaryWordsThatLookLikeCounts() {
        var facts = new DailyReportFacts(DATE, 1, 1, 83, 0, 0, 0, 0, null, null, null, 0, 0);
        assertDoesNotThrow(() -> HandoverBriefingSummary.validateNarrative("이번 수유 기록을 확인했어요.", facts));
    }

    @Test
    void showsFourLabelsEvenWhenOnlyCryingWasRecorded() {
        var facts = new DailyReportFacts(DATE, 0, 0, 0, 0, 0, 0, 0, null, null, null, 0, 1);
        assertEquals("""
                울음: 1회
                수면: 기록 없음
                체온: 기록 없음
                수유: 기록 없음""", HandoverBriefingSummary.cardLines(facts));
    }

    @Test
    void distinguishesPartialMeasurementsAndOngoingSleep() {
        var facts = new DailyReportFacts(DATE, 3, 2, 180, 2, 1, 95, 2, 36.65, 36.5, 36.8, 4, 1);
        assertEquals("""
                울음: 1회
                수면: 완료 2회 · 1시간 35분 · 진행 중 1건
                체온: 2회 · 평균 36.7°C · 최저 36.5°C · 최고 36.8°C
                수유: 3회 중 2회 측정 · 측정 합계 180mL""", HandoverBriefingSummary.cardLines(facts));
    }

    @Test
    void hidesOldBulletCardAndKeepsAnUnrelatedFinalLine() {
        String saved = "- 수면: 진행 중 1건\r\n- 기저귀: 기록 0회\r\n한 줄 정리: 수면 중입니다.";
        assertEquals("- 수면: 진행 중 1건\n한 줄 정리: 수면 중입니다.", HandoverBriefingSummary.forDisplay(saved));
    }

    @Test
    void oldDiaperOnlySummaryDoesNotImplyThereWasOtherCare() {
        String saved = "수면: 기록 없음\n기저귀: 2회\n한 줄 정리: 기저귀를 두 번 교체했습니다.";
        assertEquals("수면: 기록 없음\n한 줄 정리: 표시할 기록이 없습니다.", HandoverBriefingSummary.forDisplay(saved));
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
