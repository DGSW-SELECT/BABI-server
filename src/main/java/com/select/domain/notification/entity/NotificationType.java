package com.select.domain.notification.entity;

public enum NotificationType {
    SCHEDULE_CREATED("캘린더에 일정이 등록됐어요"),
    SCHEDULE_UPDATED("캘린더 일정이 변경됐어요");

    private final String title;

    NotificationType(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
