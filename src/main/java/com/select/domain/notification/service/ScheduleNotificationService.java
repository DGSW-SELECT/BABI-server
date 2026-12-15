package com.select.domain.notification.service;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.notification.entity.NotificationType;
import com.select.domain.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ScheduleNotificationService {
    private final NotificationRepository notifications;
    private final BabyAccessRepository access;
    private final Clock clock;

    public ScheduleNotificationService(NotificationRepository notifications, BabyAccessRepository access, Clock clock) {
        this.notifications = notifications;
        this.access = access;
        this.clock = clock;
    }

    public void scheduleCreated(Long babyId, Long scheduleId, LocalDateTime createdAt) {
        notifyReaders(babyId, scheduleId, NotificationType.SCHEDULE_CREATED, createdAt);
    }

    public void scheduleUpdated(Long babyId, Long scheduleId) {
        // 변경 전 알림을 읽던 요청이 새 알림까지 읽음 처리하지 않도록 새 ID를 발급한다.
        notifications.deleteForSchedule(babyId, scheduleId);
        notifyReaders(babyId, scheduleId, NotificationType.SCHEDULE_UPDATED, LocalDateTime.now(clock).withNano(0));
    }

    public void scheduleDeleted(Long babyId, Long scheduleId) {
        notifications.deleteForSchedule(babyId, scheduleId);
    }

    private void notifyReaders(Long babyId, Long scheduleId, NotificationType type, LocalDateTime createdAt) {
        var recipients = access.findReaderMemberIds(babyId, BabyFeature.CARE);
        notifications.saveForRecipients(babyId, scheduleId, recipients, type.name(), createdAt);
    }
}
