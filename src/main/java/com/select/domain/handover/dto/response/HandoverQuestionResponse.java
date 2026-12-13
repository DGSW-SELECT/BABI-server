package com.select.domain.handover.dto.response;

import java.time.LocalDate;

public record HandoverQuestionResponse(LocalDate recordDate, String answer) {
}
