package com.select.domain.notification.service;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.notification.dto.response.NotificationCountResponse;
import com.select.domain.notification.dto.response.NotificationListResponse;
import com.select.domain.notification.dto.response.NotificationResponse;
import com.select.domain.notification.entity.NotificationType;
import com.select.domain.notification.repository.NotificationRepository;
import com.select.domain.notification.repository.NotificationRepository.NotificationRow;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

@Service
public class NotificationService {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final NotificationRepository notifications;
    private final BabyAccessRepository access;
    private final BabyRepository babies;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public NotificationService(NotificationRepository notifications, BabyAccessRepository access,
            BabyRepository babies, Clock clock, PlatformTransactionManager manager) {
        this.notifications = notifications;
        this.access = access;
        this.babies = babies;
        this.clock = clock;
        this.transactions = new TransactionTemplate(manager);
    }

    @Transactional(readOnly = true)
    public NotificationListResponse list(Long babyId, Long userId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new BusinessException(ErrorCode.VALIDATION_ERROR);
        Long memberId = requireReader(userId, babyId);
        var rows = notifications.find(babyId, memberId, size + 1, (long) page * size);
        LocalDate today = LocalDate.now(clock);
        var items = rows.stream().limit(size).map(row -> toResponse(row, today)).toList();
        return new NotificationListResponse(items, notifications.countUnread(babyId, memberId),
                page, size, rows.size() > size);
    }

    @Transactional(readOnly = true)
    public NotificationCountResponse unreadCount(Long babyId, Long userId) {
        return new NotificationCountResponse(notifications.countUnread(babyId, requireReader(userId, babyId)));
    }

    @Transactional(propagation = Propagation.NEVER)
    public NotificationCountResponse markRead(Long babyId, Long userId, Long notificationId) {
        return withInboxAccess(babyId, userId, memberId -> {
            if (!notifications.markRead(babyId, memberId, notificationId, LocalDateTime.now(clock).withNano(0))) {
                throw new BusinessException(ErrorCode.NOT_FOUND);
            }
        });
    }

    @Transactional(propagation = Propagation.NEVER)
    public NotificationCountResponse markAllRead(Long babyId, Long userId) {
        return withInboxAccess(babyId, userId, memberId ->
                notifications.markAllRead(babyId, memberId, LocalDateTime.now(clock).withNano(0)));
    }

    private NotificationCountResponse withInboxAccess(Long babyId, Long userId, Consumer<Long> change) {
        // 읽음 표시는 일정 자체를 수정하지 않으므로 조회 권한으로 본인의 알림만 변경한다.
        requireReader(userId, babyId);
        return transactions.execute(status -> {
            babies.findByIdForUpdate(babyId)
                    .orElseThrow(() -> new AccessDeniedException("알림 접근 권한이 없습니다."));
            Long memberId = requireReader(userId, babyId);
            change.accept(memberId);
            return new NotificationCountResponse(notifications.countUnread(babyId, memberId));
        });
    }

    private Long requireReader(Long userId, Long babyId) {
        return access.findMemberId(userId, babyId, BabyFeature.CARE.readPermission(), false)
                .orElseThrow(() -> new AccessDeniedException("알림 접근 권한이 없습니다."));
    }

    private NotificationResponse toResponse(NotificationRow row, LocalDate today) {
        LocalDate date = row.createdAt().toLocalDate();
        String day = date.toString();
        if (date.equals(today)) day = "오늘";
        else if (date.equals(today.minusDays(1))) day = "어제";
        String body = row.date() + " " + TIME.format(row.time()) + " · " + row.title();
        String timeLabel = day + " " + TIME.format(row.createdAt());
        return new NotificationResponse(Long.toString(row.id()), row.scheduleId(), row.type(),
                NotificationType.valueOf(row.type()).title(), body, row.createdAt(), timeLabel, row.read());
    }
}
