package com.select.domain.schedule.service;

import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.dto.response.ScheduleResponse;
import com.select.domain.schedule.repository.ScheduleRepository;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.care.exception.CareRecordException;
import com.select.global.exception.ErrorCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.DateTimeException;
import java.util.List;

@Service
public class ScheduleService {
    private final BabyAccessRepository access;
    private final BabyRepository babies;
    private final ScheduleRepository schedules;
    private final TransactionTemplate transactions;

    public ScheduleService(BabyAccessRepository access, BabyRepository babies, ScheduleRepository schedules,
            PlatformTransactionManager manager) {
        this.access = access;
        this.babies = babies;
        this.schedules = schedules;
        this.transactions = new TransactionTemplate(manager);
    }

    @Transactional(propagation = Propagation.NEVER)
    public ScheduleResponse create(Long babyId, Long userId, ScheduleCreateRequest request) {
        LocalDate date = date(request.scheduledDate());
        LocalTime time;
        try {
            if (!request.scheduledTime().matches("\\d{2}:\\d{2}")) throw new IllegalArgumentException();
            time = LocalTime.parse(request.scheduledTime(), DateTimeFormatter.ISO_LOCAL_TIME);
        } catch (IllegalArgumentException | DateTimeException e) { throw invalid(); }
        requireMember(userId, babyId, "CARE_WRITE", true);
        return transactions.execute(status -> {
            babies.findByIdForUpdate(babyId);
            Long memberId = requireMember(userId, babyId, "CARE_WRITE", true);
            return schedules.save(babyId, memberId, request.title(), date, time, request.memo());
        });
    }

    @Transactional(readOnly = true)
    public List<ScheduleResponse> list(Long babyId, Long userId, String from, String to) {
        LocalDate start = date(from), end = date(to);
        if (start.isAfter(end)) throw invalid();
        requireMember(userId, babyId, "CARE_READ", false);
        return schedules.find(babyId, start, end);
    }

    private LocalDate date(String value) {
        try {
            if (value == null || !value.matches("\\d{4}-\\d{2}-\\d{2}")) throw new IllegalArgumentException();
            LocalDate parsed = LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
            if (parsed.getYear() < 1000) throw new IllegalArgumentException();
            return parsed;
        } catch (IllegalArgumentException | DateTimeException e) { throw invalid(); }
    }

    private CareRecordException invalid() { return new CareRecordException(ErrorCode.VALIDATION_ERROR); }
    private Long requireMember(Long userId, Long babyId, String permission, boolean writing) {
        return access.findMemberId(userId, babyId, permission, writing)
                .orElseThrow(() -> new AccessDeniedException("일정 접근 권한이 없습니다."));
    }
}
