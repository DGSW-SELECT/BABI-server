package com.select.domain.schedule.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record ScheduleResponse(Long id, Long babyId, Long authorMemberId, String title, LocalDate scheduledDate,
            @JsonFormat(pattern = "HH:mm") LocalTime scheduledTime, String memo, LocalDateTime createdAt) {}
