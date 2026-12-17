package com.select.domain.notification.controller;

import com.select.domain.notification.dto.response.NotificationCountResponse;
import com.select.domain.notification.dto.response.NotificationListResponse;
import com.select.domain.notification.service.NotificationService;
import com.select.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/babies/{babyId}/notifications")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @Operation(summary = "내 앱 알림 최신순 조회")
    @GetMapping
    public ApiResponse<NotificationListResponse> list(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success("알림을 조회했습니다.", service.list(babyId, Long.valueOf(userId), page, size));
    }

    @Operation(summary = "내가 읽지 않은 알림 수 조회")
    @GetMapping("/unread-count")
    public ApiResponse<NotificationCountResponse> unreadCount(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId) {
        return ApiResponse.success("읽지 않은 알림 수를 조회했습니다.", service.unreadCount(babyId, Long.valueOf(userId)));
    }

    @Operation(summary = "내 알림 한 건 읽음 처리")
    @PatchMapping("/{notificationId}/read")
    public ApiResponse<NotificationCountResponse> markRead(@PathVariable Long babyId,
            @PathVariable Long notificationId, @AuthenticationPrincipal String userId) {
        return ApiResponse.success("알림을 읽었습니다.",
                service.markRead(babyId, Long.valueOf(userId), notificationId));
    }

    @Operation(summary = "선택한 아기의 내 알림 모두 읽음 처리")
    @PatchMapping("/read-all")
    public ApiResponse<NotificationCountResponse> markAllRead(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId) {
        return ApiResponse.success("모든 알림을 읽었습니다.", service.markAllRead(babyId, Long.valueOf(userId)));
    }
}
