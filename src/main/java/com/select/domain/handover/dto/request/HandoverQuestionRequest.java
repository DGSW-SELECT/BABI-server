package com.select.domain.handover.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HandoverQuestionRequest(
        @NotBlank(message = "질문을 입력해 주세요.")
        @Size(max = 300, message = "질문은 300자 이하로 입력해 주세요.")
        @Schema(example = "오늘 수유량은 얼마야?")
        String question
) {
}
