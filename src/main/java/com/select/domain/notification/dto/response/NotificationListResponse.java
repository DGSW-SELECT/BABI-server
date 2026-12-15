package com.select.domain.notification.dto.response;

import java.util.List;

public record NotificationListResponse(
        List<NotificationResponse> notifications,
        long unreadCount,
        int page,
        int size,
        boolean hasNext
) {
}
