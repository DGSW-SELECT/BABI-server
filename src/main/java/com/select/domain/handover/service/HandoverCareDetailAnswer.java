package com.select.domain.handover.service;

import com.select.domain.handover.dto.HandoverCareDetails;
import com.select.domain.handover.dto.HandoverCareDetails.Cry;
import com.select.domain.handover.dto.HandoverCareDetails.Sleep;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.function.Function;

final class HandoverCareDetailAnswer {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private HandoverCareDetailAnswer() {
    }

    static String format(List<Focus> topics, HandoverCareDetails details, LocalDate date) {
        StringJoiner answer = new StringJoiner("\n");
        for (Focus topic : topics) {
            answer.add(switch (topic) {
                case TEMP_DETAILS -> list("체온", details.temperatures(),
                        row -> TIME.format(row.time()) + " · " + row.celsius().toPlainString() + "°C");
                case SLEEP_DETAILS -> list("수면", details.sleeps(), row -> sleep(row, date));
                case CRY_DETAILS -> list("울음", details.cries(), HandoverCareDetailAnswer::cry);
                default -> throw new IllegalArgumentException("건별 조회 항목이 아닙니다.");
            });
        }
        return answer.toString();
    }

    private static <T> String list(String name, List<T> rows, Function<T, String> line) {
        if (rows.isEmpty()) {
            return "오늘 " + name + " 기록이 없습니다.";
        }
        StringBuilder result = new StringBuilder("오늘 ").append(name).append(" 기록 ").append(rows.size()).append("건");
        int index = 1;
        for (T row : rows) {
            result.append('\n').append(index++).append(". ").append(line.apply(row));
        }
        return result.toString();
    }

    private static String sleep(Sleep row, LocalDate date) {
        var start = date.atStartOfDay();
        var end = date.plusDays(1).atStartOfDay();
        var from = row.start().isBefore(start) ? start : row.start();
        String range = TIME.format(from) + "~";
        if (row.end() == null) {
            return range + " · 진행 중" + (row.start().isBefore(start) ? " (오늘 구간)" : "");
        }
        var to = row.end().isAfter(end) ? end : row.end();
        long minutes = Duration.between(from, to).toMinutes();
        String duration = from.equals(to) ? "0분"
                : minutes == 0 ? "1분 미만" : HandoverRecordAnswer.durationLabel(minutes);
        String note = row.start().isBefore(start) || row.end().isAfter(end) ? " (오늘 구간)" : "";
        return range + (to.equals(end) ? "24:00" : TIME.format(to)) + " · " + duration + note;
    }

    private static String cry(Cry row) {
        // 임의 문자열이 저장될 수 있어 확인한 유형만 표시한다.
        String type = switch (row.type() == null ? "" : row.type().toUpperCase(Locale.ROOT)) {
            case "HUNGER", "HUNGRY" -> "배고픔";
            case "SLEEPINESS", "TIRED" -> "졸림";
            case "DISCOMFORT" -> "불편함";
            case "PAIN" -> "통증 의심";
            case "BELLY_PAIN" -> "복통 의심";
            case "BURPING" -> "트림";
            case "OTHER" -> "기타";
            default -> "유형 미기록";
        };
        return TIME.format(row.time()) + " · " + type;
    }
}
