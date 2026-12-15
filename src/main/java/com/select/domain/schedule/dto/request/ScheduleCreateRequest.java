package com.select.domain.schedule.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ScheduleCreateRequest(@NotBlank @Size(max = 100) String title,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}") String scheduledDate,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}") String scheduledTime,
            @Size(max = 500) String memo) {}
