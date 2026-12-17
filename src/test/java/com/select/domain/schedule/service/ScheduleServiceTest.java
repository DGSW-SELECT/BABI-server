package com.select.domain.schedule.service;

import com.select.domain.baby.entity.Baby;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.notification.service.ScheduleNotificationService;
import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.dto.request.ScheduleUpdateRequest;
import com.select.domain.schedule.repository.ScheduleRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
    private final ScheduleNotificationService notifications = mock(ScheduleNotificationService.class);
    private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
    private final ScheduleService service = new ScheduleService(
            access, babies, schedules, notifications, new TransactionTemplate(manager));

    private enum Write { CREATE, UPDATE, DELETE }

    private void write(Write action) {
        switch (action) {
            case CREATE -> service.create(1L, 2L, new ScheduleCreateRequest("예약", "2026-12-20", "10:30", null));
            case UPDATE -> {
                var patch = new ScheduleUpdateRequest();
                patch.setTitle("변경된 예약");
                service.update(1L, 2L, 4L, patch);
            }
            case DELETE -> service.delete(1L, 2L, 4L);
        }
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void rejectsMissingPermissionBeforeOpeningTransaction(Write action) {
        when(access.findMemberId(2L, 1L, "CARE_WRITE", true)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> write(action));

        verifyNoInteractions(manager, babies, schedules, notifications);
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void rejectsPermissionRevokedWhileWaitingForBabyLock(Write action) {
        var transaction = mock(TransactionStatus.class);
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(transaction);
        when(access.findMemberId(2L, 1L, "CARE_WRITE", true))
                .thenReturn(Optional.of(3L)).thenReturn(Optional.empty());
        when(babies.findByIdForUpdate(1L)).thenReturn(Optional.of(mock(Baby.class)));

        assertThrows(AccessDeniedException.class, () -> write(action));

        var order = inOrder(access, manager, babies);
        order.verify(access).findMemberId(2L, 1L, "CARE_WRITE", true);
        order.verify(manager).getTransaction(any(TransactionDefinition.class));
        order.verify(babies).findByIdForUpdate(1L);
        order.verify(access).findMemberId(2L, 1L, "CARE_WRITE", true);
        order.verify(manager).rollback(transaction);
        verifyNoInteractions(schedules, notifications);
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void rollsBackWhenBabyDisappearsBeforeLock(Write action) {
        var transaction = mock(TransactionStatus.class);
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(transaction);
        when(access.findMemberId(2L, 1L, "CARE_WRITE", true)).thenReturn(Optional.of(3L));
        when(babies.findByIdForUpdate(1L)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> write(action));

        verify(babies).findByIdForUpdate(1L);
        verify(manager).rollback(transaction);
        verifyNoInteractions(schedules, notifications);
    }
}
