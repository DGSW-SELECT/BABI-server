package com.select.domain.handover.service;

import com.select.domain.care.entity.FeedingType;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HandoverRecordAnswerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 13);
    private static final DailyReportFacts FACTS = new DailyReportFacts(
            DATE, 3, 2, 180, 2, 1, 95, 2, 36.65, 36.5, 36.8, 4, 1);

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            오늘 수유 몇 번 했어? | 오늘 수유 기록은 3회입니다.
            수유량을 기록한 건수 알려주세요 | 오늘 전체 수유 3회 중 2회에 수유량을 기록했습니다.
            오늘 하루 수유량 알려줘 | 오늘 전체 수유 3회 중 수유량을 기록한 2회의 합계는 180mL입니다.
            수유 기록 | 오늘 전체 수유 3회 중 수유량을 기록한 2회의 합계는 180mL입니다.
            잠을 몇 번 잤어? | 오늘 완료된 수면 기록은 2회입니다. 진행 중인 수면 기록은 1건입니다.
            지금 자고 있어? | 진행 중인 수면 기록은 1건입니다.
            아직 자고 있어? | 진행 중인 수면 기록은 1건입니다.
            오늘 몇 시간 잤나요? | 오늘 완료된 수면 2회의 합계는 1시간 35분입니다. 진행 중인 수면 기록은 1건입니다.
            수면 기록 | 오늘 완료된 수면 2회의 합계는 1시간 35분입니다. 진행 중인 수면 기록은 1건입니다.
            체온 평균 알려줘 | 오늘 평균 체온은 36.7°C입니다.
            오늘 체온 몇 번 측정했어? | 오늘 체온을 2회 측정했습니다.
            최고 체온이 몇 도였어? | 오늘 최고 체온은 36.8°C입니다.
            최저 체온은? | 오늘 최저 체온은 36.5°C입니다.
            체온 | 오늘 체온을 2회 측정했습니다. 평균은 36.7°C, 최저는 36.5°C, 최고는 36.8°C입니다.
            기저귀 몇 번 갈았어? | 오늘 기저귀 교체 기록은 4회입니다.
            몇 번 울었어? | 오늘 울음 기록은 1회입니다.
            """)
    void answersEachSupportedMetricFromTodaysFacts(String question, String expected) {
        assertEquals(expected, answer(question, FACTS));
    }

    @Test
    void answersMultipleMetricsInOrderWithoutRepeatingThem() {
        assertEquals("오늘 최고 체온은 36.8°C입니다. 오늘 수유 기록은 3회입니다.",
                answer("최고 체온, 수유 횟수, 최고 체온 알려줘", FACTS));
    }

    @Test
    void mentionsAnOngoingSleepOnlyOnceAcrossMultipleTopics() {
        assertEquals("오늘 완료된 수면 2회의 합계는 1시간 35분입니다. 진행 중인 수면 기록은 1건입니다.",
                answer("오늘 수면 시간, 지금 자고 있어?", FACTS));
    }

    @Test
    void distinguishesMissingAmountsFromMeasuredZero() {
        var unmeasured = new DailyReportFacts(DATE, 1, 0, 0, 0, 0, 0, 0, null, null, null, 0, 0);
        var measuredZero = new DailyReportFacts(DATE, 1, 1, 0, 0, 0, 0, 0, null, null, null, 0, 0);

        assertEquals("오늘 수유 기록은 1회이며, 수유량은 기록되지 않았습니다.", answer("오늘 수유량은 얼마야?", unmeasured));
        assertEquals("오늘 전체 수유 1회의 합계는 0mL입니다.", answer("오늘 수유량은 얼마야?", measuredZero));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            오늘 분유 몇 ml 먹었어? | 오늘 분유 1회의 합계는 120mL입니다.
            오늘 모유 몇 ml 먹었어? | 오늘 모유 2회 중 모유량을 기록한 1회의 합계는 60mL입니다.
            분유 몇 번 먹었어? | 오늘 분유 기록은 1회입니다.
            모유 수유를 몇 번 했어? | 오늘 모유 기록은 2회입니다.
            모유량을 측정한 횟수 | 오늘 모유 2회 중 1회에 모유량을 기록했습니다.
            분유량, 모유량, 수유 횟수 | 오늘 분유 1회의 합계는 120mL입니다. 오늘 모유 2회 중 모유량을 기록한 1회의 합계는 60mL입니다. 오늘 수유 기록은 3회입니다.
            """)
    void usesOnlyTheRequestedMilkType(String question, String expected) {
        var byType = Map.of(FeedingType.FORMULA, feedingFacts(1, 1, 120),
                FeedingType.BREAST_MILK, feedingFacts(2, 1, 60));
        var topics = HandoverQuestionFocus.topicsFrom(question).orElseThrow();

        assertEquals(expected, HandoverRecordAnswer.format(topics, FACTS, byType));
    }

    @Test
    void distinguishesNoRecordsUnmeasuredAndMeasuredZeroForOneMilkType() {
        var topics = HandoverQuestionFocus.topicsFrom("오늘 모유 몇 ml 먹었어?").orElseThrow();

        assertEquals("오늘 모유 기록이 없습니다.",
                HandoverRecordAnswer.format(topics, FACTS, Map.of(FeedingType.BREAST_MILK, feedingFacts(0, 0, 0))));
        assertEquals("오늘 모유 기록은 1회이며, 모유량은 기록되지 않았습니다.",
                HandoverRecordAnswer.format(topics, FACTS, Map.of(FeedingType.BREAST_MILK, feedingFacts(1, 0, 0))));
        assertEquals("오늘 모유 1회의 합계는 0mL입니다.",
                HandoverRecordAnswer.format(topics, FACTS, Map.of(FeedingType.BREAST_MILK, feedingFacts(1, 1, 0))));
        assertThrows(IllegalArgumentException.class, () -> HandoverRecordAnswer.format(topics, FACTS));
    }

    private DailyReportFacts feedingFacts(long count, long measured, long ml) {
        return new DailyReportFacts(DATE, count, measured, ml, 0, 0, 0, 0, null, null, null, 0, 0);
    }

    @Test
    void missingCategoriesAreNotReportedAsZeroOrNormal() {
        var onlyFeedings = new DailyReportFacts(DATE, 2, 2, 180, 0, 0, 0, 0, null, null, null, 0, 0);

        assertEquals("오늘 수면 기록이 없습니다. 오늘 체온 기록이 없습니다. 오늘 기저귀 교체 기록이 없습니다. 오늘 울음 기록이 없습니다.",
                answer("수면, 최고 체온, 체온 평균, 기저귀, 울음", onlyFeedings));
    }

    @Test
    void ongoingSleepDoesNotImplyZeroMinutesOfSleep() {
        var ongoing = new DailyReportFacts(DATE, 0, 0, 0, 0, 1, 0, 0, null, null, null, 0, 0);

        assertEquals("오늘 완료된 수면 기록이 없습니다. 진행 중인 수면 기록은 1건입니다.",
                answer("수면 시간은 얼마나 돼?", ongoing));
    }

    @Test
    void describesSubminuteSleepsWithoutClaimingTheirCombinedDuration() {
        var completed = new DailyReportFacts(DATE, 0, 0, 0, 2, 0, 0, 0, null, null, null, 0, 0);

        assertEquals("오늘 완료된 수면은 2회이며, 합계는 1분 미만입니다.", answer("얼마나 잤어?", completed));
        assertEquals("오늘 체온 기록이 없습니다.", answer("체온 몇 번 쟀어?", completed));
    }

    @ParameterizedTest
    @CsvSource({"35, 35분", "120, 2시간"})
    void formatsCompletedSleepWithoutEmptyUnits(long minutes, String duration) {
        var completed = new DailyReportFacts(DATE, 0, 0, 0, 1, 0, minutes, 0, null, null, null, 0, 0);

        assertEquals("오늘 완료된 수면 1회의 합계는 " + duration + "입니다.", answer("오늘 수면 시간", completed));
        assertEquals("진행 중인 수면 기록이 없습니다.", answer("지금 자고 있어?", completed));
    }

    private String answer(String question, DailyReportFacts facts) {
        return HandoverRecordAnswer.format(HandoverQuestionFocus.topicsFrom(question).orElseThrow(), facts);
    }
}
