package com.select.domain.handover.dto;

import com.select.domain.report.dto.response.DailyReportFacts;

import java.time.LocalTime;
import java.util.List;

// 개별 수유 내역은 서버 답변에만 사용하고 AI에 전달하는 통계와 분리한다.
public record HandoverQuestionRecords(DailyReportFacts facts, List<Feeding> feedings) {
    public record Feeding(LocalTime time, String type, Integer amountMl) {
    }
}
