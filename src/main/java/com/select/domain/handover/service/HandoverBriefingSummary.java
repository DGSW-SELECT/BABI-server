package com.select.domain.handover.service;

import com.select.domain.report.dto.response.DailyReportFacts;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.select.domain.handover.service.HandoverRecordAnswer.celsius;
import static com.select.domain.handover.service.HandoverRecordAnswer.durationLabel;

final class HandoverBriefingSummary {

    private static final String NO_RECORD = "기록 없음";

    private static final Pattern OLD_DIAPER_CARD = Pattern.compile("^\\h*(?:[-*•]\\h*)?기저귀\\h*[:：]");
    private static final Pattern DISPLAY_CARD = Pattern.compile("^(울음|수면|체온|수유):");

    private HandoverBriefingSummary() {
    }

    static boolean hasCardRecords(DailyReportFacts facts) {
        return facts.cryCount() > 0 || facts.completedSleepCount() > 0 || facts.ongoingSleepCount() > 0
                || facts.temperatureCount() > 0 || facts.feedingCount() > 0;
    }

    // 인수 화면은 줄 맨 앞의 항목명과 콜론으로 카드를 찾는다.
    static String cardLines(DailyReportFacts facts) {
        return String.join("\n",
                "울음: " + count(facts.cryCount()),
                "수면: " + sleep(facts),
                "체온: " + temperature(facts),
                "수유: " + feeding(facts));
    }

    // 과거 전달본은 원본을 보존하고, 당시 저장된 카드만으로 표시 내용을 구성한다.
    static String forDisplay(String summary) {
        if (!summary.contains("기저귀")) {
            return summary;
        }
        String visible = summary.lines()
                .filter(line -> !OLD_DIAPER_CARD.matcher(line).find())
                .collect(Collectors.joining("\n"));
        int lastBreak = visible.lastIndexOf('\n');
        String lastLine = visible.substring(lastBreak + 1).strip();
        if (!lastLine.startsWith("한 줄 정리:") || !lastLine.contains("기저귀")) {
            return visible.isBlank() ? "표시할 기록이 없습니다." : visible;
        }
        String body = visible.substring(0, lastBreak + 1);
        String recap = body.lines()
                .map(line -> line.strip().replaceFirst("^[-*•]\\h*", ""))
                .filter(line -> DISPLAY_CARD.matcher(line).find() && !line.endsWith(": " + NO_RECORD))
                .map(line -> line.replaceFirst(":", ""))
                .collect(Collectors.joining(", "));
        return body + "한 줄 정리: " + (recap.isEmpty() ? "표시할 기록이 없습니다." : recap);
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
