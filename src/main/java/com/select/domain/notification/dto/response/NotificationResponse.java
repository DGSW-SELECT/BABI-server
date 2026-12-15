package com.select.domain.notification.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record NotificationResponse(
        String id,
        Long scheduleId,
        String type,
        String title,
        String body,
        LocalDateTime createdAt,
        String timeLabel,
        @JsonProperty("isRead") boolean isRead
) {
}
