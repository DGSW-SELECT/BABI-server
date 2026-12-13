package com.select.domain.handover.service;

import com.select.domain.report.dto.response.DailyReportFacts;

public interface HandoverBriefingGenerator {

    String generate(DailyReportFacts facts);

    /** questionFocus is a server-selected description. Never pass a guardian's raw message. */
    String answer(DailyReportFacts facts, String questionFocus);
}
