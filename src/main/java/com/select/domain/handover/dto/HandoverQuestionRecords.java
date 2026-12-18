package com.select.domain.handover.dto;

import com.select.domain.report.dto.response.DailyReportFacts;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// 개별 내역은 서버 답변에만 사용하고 AI에는 집계값만 전달한다.
public record HandoverQuestionRecords(DailyReportFacts facts, List<Feeding> feedings,
                                      List<Temperature> temperatures, List<Sleep> sleeps, List<Cry> cries) {
    public static HandoverQuestionRecords summary(DailyReportFacts facts) {
        return new HandoverQuestionRecords(facts, List.of(), List.of(), List.of(), List.of());
    }

    public record Feeding(LocalTime time, String type, Integer amountMl) {
    }

    public record Temperature(LocalTime time, BigDecimal celsius) {
    }

    public record Sleep(LocalDateTime start, LocalDateTime end) {
    }

    public record Cry(LocalTime time, String type) {
    }
}
