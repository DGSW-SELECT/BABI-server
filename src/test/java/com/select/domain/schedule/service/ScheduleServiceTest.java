package com.select.domain.schedule.service;

import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.repository.ScheduleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ScheduleServiceTest {
    private final BabyAccessRepository access = mock(BabyAccessRepository.class);
    private final BabyRepository babies = mock(BabyRepository.class);
    private final ScheduleRepository schedules = mock(ScheduleRepository.class);
    private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    private final ScheduleService service = new ScheduleService(access, babies, schedules, new TransactionTemplate(manager));
    private final ScheduleCreateRequest request = new ScheduleCreateRequest("예약", "2026-12-20", "10:30", null);

    @Test
    void rejectsMissingPermissionBeforeOpeningTransaction() {
        when(access.findMemberId(2L, 1L, "CARE_WRITE", true)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> service.create(1L, 2L, request));

        verifyNoInteractions(manager, babies, schedules);
    }

    @Test
    void rejectsPermissionRevokedWhileWaitingForBabyLock() {
        var transaction = mock(TransactionStatus.class);
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(transaction);
        when(access.findMemberId(2L, 1L, "CARE_WRITE", true)).thenReturn(Optional.of(3L));
        when(babies.findByIdForUpdate(1L)).thenAnswer(invocation -> {
            when(access.findMemberId(2L, 1L, "CARE_WRITE", true)).thenReturn(Optional.empty());
            return Optional.empty();
        });

        assertThrows(AccessDeniedException.class, () -> service.create(1L, 2L, request));

        var order = inOrder(access, manager, babies);
        order.verify(access).findMemberId(2L, 1L, "CARE_WRITE", true);
        order.verify(manager).getTransaction(any(TransactionDefinition.class));
        order.verify(babies).findByIdForUpdate(1L);
        order.verify(access).findMemberId(2L, 1L, "CARE_WRITE", true);
        order.verify(manager).rollback(transaction);
        verifyNoInteractions(schedules);
    }
}
