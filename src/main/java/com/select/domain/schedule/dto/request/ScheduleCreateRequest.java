package com.select.domain.schedule.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ScheduleCreateRequest(
        @NotBlank @Size(max = 100)
        @JsonDeserialize(using = ScheduleStringDeserializer.class) String title,
        @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}")
        @JsonDeserialize(using = ScheduleStringDeserializer.class) String scheduledDate,
        @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}")
        @JsonDeserialize(using = ScheduleStringDeserializer.class) String scheduledTime,
        @Size(max = 500)
        @JsonDeserialize(using = ScheduleStringDeserializer.class) String memo
) {
    public ScheduleCreateRequest {
        if (title != null) title = title.strip();
    }
}
