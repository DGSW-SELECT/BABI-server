package com.select.domain.schedule.service;

import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.notification.service.ScheduleNotificationService;
import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.dto.request.ScheduleUpdateRequest;
import com.select.domain.schedule.dto.response.ScheduleResponse;
import com.select.domain.schedule.repository.ScheduleRepository;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

@Service
public class ScheduleService {
    private final BabyAccessRepository access;
    private final BabyRepository babies;
    private final ScheduleRepository schedules;
    private final ScheduleNotificationService notifications;
    private final TransactionTemplate transactions;

    public ScheduleService(BabyAccessRepository access, BabyRepository babies, ScheduleRepository schedules,
            ScheduleNotificationService notifications, PlatformTransactionManager manager) {
        this.access = access;
        this.babies = babies;
        this.schedules = schedules;
        this.notifications = notifications;
        this.transactions = new TransactionTemplate(manager);
    }

    @Transactional(propagation = Propagation.NEVER)
    public ScheduleResponse create(Long babyId, Long userId, ScheduleCreateRequest request) {
        LocalDate date = date(request.scheduledDate());
        LocalTime time = time(request.scheduledTime());
        return withWriteAccess(babyId, userId, memberId -> {
            ScheduleResponse created = schedules.save(babyId, memberId, request.title(), date, time, memo(request.memo()));
            notifications.scheduleCreated(babyId, created.id(), created.createdAt());
            return created;
        });
    }

    @Transactional(readOnly = true)
    public List<ScheduleResponse> list(Long babyId, Long userId, String from, String to) {
        LocalDate start = date(from), end = date(to);
        if (start.isAfter(end) || ChronoUnit.DAYS.between(start, end) >= 366) throw invalid();
        requireMember(userId, babyId, "CARE_READ", false);
        return schedules.find(babyId, start, end);
    }

    @Transactional(readOnly = true)
    public ScheduleResponse get(Long babyId, Long userId, Long scheduleId) {
        requireMember(userId, babyId, "CARE_READ", false);
        return requireSchedule(babyId, scheduleId);
    }

    @Transactional(propagation = Propagation.NEVER)
    public ScheduleResponse update(Long babyId, Long userId, Long scheduleId, ScheduleUpdateRequest request) {
        if (request.getTitle() == null && request.getScheduledDate() == null
                && request.getScheduledTime() == null && !request.hasMemo()) throw invalid();

        LocalDate date = request.getScheduledDate() == null ? null : date(request.getScheduledDate());
        LocalTime time = request.getScheduledTime() == null ? null : time(request.getScheduledTime());
        return withWriteAccess(babyId, userId, memberId -> {
            ScheduleResponse current = requireSchedule(babyId, scheduleId);
            String title = request.getTitle() == null ? current.title() : request.getTitle();
            LocalDate scheduledDate = date == null ? current.scheduledDate() : date;
            LocalTime scheduledTime = time == null ? current.scheduledTime() : time;
            String memo = request.hasMemo() ? memo(request.getMemo()) : current.memo();
            if (title.equals(current.title()) && scheduledDate.equals(current.scheduledDate())
                    && scheduledTime.equals(current.scheduledTime()) && Objects.equals(memo, current.memo())) {
                return current;
            }
            if (schedules.update(babyId, scheduleId, title, scheduledDate, scheduledTime, memo) != 1) {
                throw new BusinessException(ErrorCode.NOT_FOUND);
            }
            notifications.scheduleUpdated(babyId, scheduleId);
            return requireSchedule(babyId, scheduleId);
        });
    }

    @Transactional(propagation = Propagation.NEVER)
    public void delete(Long babyId, Long userId, Long scheduleId) {
        withWriteAccess(babyId, userId, memberId -> {
            requireSchedule(babyId, scheduleId);
            notifications.scheduleDeleted(babyId, scheduleId);
            if (schedules.delete(babyId, scheduleId) != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
            return null;
        });
    }

    private <T> T withWriteAccess(Long babyId, Long userId, Function<Long, T> action) {
        requireMember(userId, babyId, "CARE_WRITE", true);
        return transactions.execute(status -> {
            babies.findByIdForUpdate(babyId)
                    .orElseThrow(() -> new AccessDeniedException("일정 접근 권한이 없습니다."));
            return action.apply(requireMember(userId, babyId, "CARE_WRITE", true));
        });
    }

    private ScheduleResponse requireSchedule(Long babyId, Long scheduleId) {
        return schedules.findById(babyId, scheduleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    private Long requireMember(Long userId, Long babyId, String permission, boolean writing) {
        return access.findMemberId(userId, babyId, permission, writing)
                .orElseThrow(() -> new AccessDeniedException("일정 접근 권한이 없습니다."));
    }

    private LocalDate date(String value) {
        if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) throw invalid();
        try {
            LocalDate parsed = LocalDate.parse(value);
            if (parsed.getYear() < 1000) throw invalid();
            return parsed;
        } catch (DateTimeException e) {
            throw invalid();
        }
    }

    private LocalTime time(String value) {
        if (value == null || !value.matches("\\d{2}:\\d{2}")) throw invalid();
        try {
            return LocalTime.parse(value);
        } catch (DateTimeException e) {
            throw invalid();
        }
    }

    private String memo(String value) { return value == null || value.isBlank() ? null : value; }

    private BusinessException invalid() { return new BusinessException(ErrorCode.VALIDATION_ERROR); }
}
