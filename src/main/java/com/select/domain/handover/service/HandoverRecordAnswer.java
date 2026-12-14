package com.select.domain.handover.service;

import com.select.domain.care.entity.FeedingType;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import com.select.domain.report.dto.response.DailyReportFacts;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class HandoverRecordAnswer {

    private HandoverRecordAnswer() {
    }

    static String format(List<Focus> topics, DailyReportFacts facts) {
        return format(topics, facts, Map.of());
    }

    static String format(List<Focus> topics, DailyReportFacts facts, Map<FeedingType, DailyReportFacts> byType) {
        // 수면 시간과 진행 여부를 함께 물어도 같은 안내는 한 번만 보여 준다.
        Set<String> sentences = new LinkedHashSet<>();
        for (Focus topic : topics) {
            switch (topic) {
                case FEEDING_COUNT, FEEDING_MEASURED, FEEDING_TOTAL, FEEDING,
                     FORMULA_COUNT, FORMULA_MEASURED, FORMULA,
                     BREAST_MILK_COUNT, BREAST_MILK_MEASURED, BREAST_MILK ->
                        sentences.add(feeding(topic, facts, byType));
                case SLEEP_COUNT, SLEEP_ONGOING, SLEEP_DURATION, SLEEPING -> addSleep(sentences, topic, facts);
                case TEMP_AVERAGE, TEMP_MAX, TEMP_MIN, TEMP_COUNT, TEMPERATURE -> sentences.add(temperature(topic, facts));
                case DIAPERS -> sentences.add(count("기저귀 교체", facts.diaperCount()));
                case CRYING -> sentences.add(count("울음", facts.cryCount()));
                case OVERVIEW -> throw new IllegalArgumentException("전체 요약은 브리핑 생성기에서 처리합니다.");
            }
        }
        return String.join(" ", sentences);
    }

    private static String count(String subject, long count) {
        if (count == 0) {
            return "오늘 " + subject + " 기록이 없습니다.";
        }
        return "오늘 " + subject + " 기록은 " + count + "회입니다.";
    }

    private static String feeding(Focus topic, DailyReportFacts all, Map<FeedingType, DailyReportFacts> byType) {
        FeedingType type = topic.feedingType();
        DailyReportFacts facts = type == null ? all : byType.get(type);
        if (facts == null) {
            throw new IllegalArgumentException("질문한 수유 종류의 집계값이 필요합니다.");
        }
        String subject = switch (type) {
            case null -> "수유";
            case FORMULA -> "분유";
            case BREAST_MILK -> "모유";
            default -> throw new IllegalArgumentException("지원하지 않는 수유 종류입니다.");
        };
        long total = facts.feedingCount();
        long measured = facts.measuredFeedingCount();
        if (total == 0 || topic == Focus.FEEDING_COUNT || topic == Focus.FORMULA_COUNT || topic == Focus.BREAST_MILK_COUNT) {
            return count(subject, total);
        }
        String amount = subject + "량";
        if (measured == 0) {
            return "오늘 " + subject + " 기록은 " + total + "회이며, " + amount + "은 기록되지 않았습니다.";
        }
        String prefix = "오늘 " + (type == null ? "전체 수유" : subject) + " " + total + "회";
        if (topic == Focus.FEEDING_MEASURED || topic == Focus.FORMULA_MEASURED || topic == Focus.BREAST_MILK_MEASURED) {
            return prefix + " 중 " + measured + "회에 " + amount + "을 기록했습니다.";
        }
        if (measured < total) {
            prefix += " 중 " + amount + "을 기록한 " + measured + "회";
        }
        return prefix + "의 합계는 " + facts.totalFeedingMl() + "mL입니다.";
    }

    private static void addSleep(Set<String> sentences, Focus topic, DailyReportFacts facts) {
        long completed = facts.completedSleepCount();
        long ongoing = facts.ongoingSleepCount();
        if (completed + ongoing == 0) {
            sentences.add("오늘 수면 기록이 없습니다.");
            return;
        }
        if (topic != Focus.SLEEP_ONGOING) {
            if (completed == 0) {
                sentences.add("오늘 완료된 수면 기록이 없습니다.");
            } else if (topic == Focus.SLEEP_COUNT) {
                sentences.add("오늘 완료된 수면 기록은 " + completed + "회입니다.");
            } else if (facts.completedSleepMinutes() == 0) {
                sentences.add("오늘 완료된 수면은 " + completed + "회이며, 합계는 1분 미만입니다.");
            } else {
                String duration = durationLabel(facts.completedSleepMinutes());
                sentences.add("오늘 완료된 수면 " + completed + "회의 합계는 " + duration + "입니다.");
            }
        }
        if (ongoing > 0) {
            sentences.add("진행 중인 수면 기록은 " + ongoing + "건입니다.");
        } else if (topic == Focus.SLEEP_ONGOING || topic == Focus.SLEEP_COUNT) {
            sentences.add("진행 중인 수면 기록이 없습니다.");
        }
    }

    static String durationLabel(long minutes) {
        long hours = minutes / 60;
        long remaining = minutes % 60;
        if (hours == 0) {
            return remaining + "분";
        }
        return remaining == 0 ? hours + "시간" : hours + "시간 " + remaining + "분";
    }

    private static String temperature(Focus topic, DailyReportFacts facts) {
        if (facts.temperatureCount() == 0) {
            return "오늘 체온 기록이 없습니다.";
        }
        if (topic == Focus.TEMP_COUNT) {
            return "오늘 체온을 " + facts.temperatureCount() + "회 측정했습니다.";
        }
        String average = celsius(facts.averageTemperatureCelsius());
        String min = celsius(facts.minTemperatureCelsius());
        String max = celsius(facts.maxTemperatureCelsius());
        return switch (topic) {
            case TEMP_AVERAGE -> "오늘 평균 체온은 " + average + "입니다.";
            case TEMP_MAX -> "오늘 최고 체온은 " + max + "입니다.";
            case TEMP_MIN -> "오늘 최저 체온은 " + min + "입니다.";
            default -> "오늘 체온을 " + facts.temperatureCount() + "회 측정했습니다. 평균은 " + average
                    + ", 최저는 " + min + ", 최고는 " + max + "입니다.";
        };
    }

    static String celsius(Double value) {
        return String.format(Locale.ROOT, "%.1f°C", value);
    }
}
