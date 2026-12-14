package com.select.domain.handover.service;

import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

@Component
@Profile("handover-fake")
public class FakeHandoverBriefingGenerator implements HandoverBriefingGenerator {

    @Override
    public String generate(DailyReportFacts facts) {
        return "한 줄 정리: 학습용 가짜 AI 브리핑입니다.";
    }

    @Override
    public String answer(DailyReportFacts facts, String questionFocus) {
        return "학습용 가짜 AI 답변입니다. 확인할 항목: " + questionFocus;
    }
}
