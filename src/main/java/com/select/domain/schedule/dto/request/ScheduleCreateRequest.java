package com.select.domain.schedule.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ScheduleCreateRequest(
        @NotNull @Size(max = 100)
        @Pattern(regexp = ScheduleCreateRequest.VISIBLE_TITLE, message = "일정 제목을 입력해 주세요.")
        String title,
        @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}") String scheduledDate,
        @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}") String scheduledTime,
        @Size(max = 500) String memo
) {
    // 공백·제어 문자·단독 결합 기호·한글 채움 문자만 있는 제목을 거부하고 이모지는 허용한다.
    static final String VISIBLE_TITLE = "(?s).*[^\\p{Z}\\p{C}\\p{M}\\u115F\\u1160\\u2800\\u3164\\uFFA0].*";
}
