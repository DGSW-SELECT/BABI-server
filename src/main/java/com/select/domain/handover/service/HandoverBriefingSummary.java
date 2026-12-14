package com.select.domain.handover.service;

import com.select.domain.report.dto.response.DailyReportFacts;

import static com.select.domain.handover.service.HandoverRecordAnswer.celsius;
import static com.select.domain.handover.service.HandoverRecordAnswer.durationLabel;

final class HandoverBriefingSummary {

    private static final String NO_RECORD = "기록 없음";

    private HandoverBriefingSummary() {
    }

    // 인수 화면은 줄 맨 앞의 항목명과 콜론으로 카드를 찾는다.
    static String cardLines(DailyReportFacts facts) {
        return String.join("\n",
                "울음: " + count(facts.cryCount()),
                "수면: " + sleep(facts),
                "체온: " + temperature(facts),
                "수유: " + feeding(facts),
                "기저귀: " + count(facts.diaperCount()));
    }

    private static String count(long count) {
        return count == 0 ? NO_RECORD : count + "회";
    }

    private static String sleep(DailyReportFacts facts) {
        long completed = facts.completedSleepCount();
        long ongoing = facts.ongoingSleepCount();
        if (completed == 0) {
            return ongoing == 0 ? NO_RECORD : "진행 중 " + ongoing + "건";
        }
        String duration = facts.completedSleepMinutes() == 0
                ? "회당 1분 미만" : durationLabel(facts.completedSleepMinutes());
        String result = completed + "회 · " + duration;
        return ongoing == 0 ? result : "완료 " + result + " · 진행 중 " + ongoing + "건";
    }

    private static String temperature(DailyReportFacts facts) {
        long count = facts.temperatureCount();
        if (count == 0) {
            return NO_RECORD;
        }
        String average = celsius(facts.averageTemperatureCelsius());
        if (count == 1) {
            return "1회 · " + average;
        }
        return count + "회 · 평균 " + average + " · 최저 " + celsius(facts.minTemperatureCelsius())
                + " · 최고 " + celsius(facts.maxTemperatureCelsius());
    }

    private static String feeding(DailyReportFacts facts) {
        long total = facts.feedingCount();
        long measured = facts.measuredFeedingCount();
        if (total == 0) {
            return NO_RECORD;
        }
        if (measured == 0) {
            return total + "회 · 수유량 미기록";
        }
        String amount = facts.totalFeedingMl() + "mL";
        return measured == total ? total + "회 · 총 " + amount
                : total + "회 중 " + measured + "회 측정 · 측정 합계 " + amount;
    }
}
