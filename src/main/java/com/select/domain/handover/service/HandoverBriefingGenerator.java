package com.select.domain.handover.service;

import com.select.domain.report.dto.response.DailyReportFacts;

public interface HandoverBriefingGenerator {

    /** 서버가 집계한 카드 다음에 표시할 '한 줄 정리: ' 문장만 반환한다. */
    String generate(DailyReportFacts facts);

    /** questionFocus is a server-selected description. Never pass a guardian's raw message. */
    String answer(DailyReportFacts facts, String questionFocus);
}
