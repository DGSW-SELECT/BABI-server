package com.select.domain.notification;

import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.request.BabyCreateRequest;
import com.select.domain.baby.service.BabyService;
import com.select.domain.notification.service.NotificationService;
import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.dto.request.ScheduleUpdateRequest;
import com.select.domain.schedule.service.ScheduleService;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.support.IsolatedMySqlProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "BABI_ISOLATED_MYSQL_TEST", matches = "enabled")
@SpringBootTest
class NotificationMySqlIntegrationTest {
    @Autowired private BabyService babies;
    @Autowired private BabyMemberRepository members;
    @Autowired private UserRepository users;
    @Autowired private ScheduleService schedules;
    @Autowired private NotificationService inbox;
    @Autowired private JdbcTemplate jdbc;
    private Long ownerId, babyId;

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        IsolatedMySqlProperties.register(registry);
    }

    @BeforeEach
    void fixture() {
        ownerId = users.saveAndFlush(new User(UUID.randomUUID() + "@example.invalid",
                "test-only-hash", "보호자")).getId();
        babyId = babies.createBaby(new BabyCreateRequest("아기", LocalDate.of(2026, 1, 1)), ownerId).babyId();
    }

    @Test
    void createsReadsReplacesAndDeletesNotificationWithSchedule() {
        var created = schedules.create(babyId, ownerId,
                new ScheduleCreateRequest("상담", "2026-12-31", "23:55", null));
        var first = inbox.list(babyId, ownerId, 0, 1).notifications().getFirst();
        assertEquals("2026-12-31 23:55 · 상담", first.body());
        assertEquals(created.id(), first.scheduleId());
        assertEquals(created.createdAt(), first.createdAt());
        assertEquals(0, inbox.markRead(babyId, ownerId, Long.valueOf(first.id())).unreadCount());
        assertTrue(inbox.list(babyId, ownerId, 0, 1).notifications().getFirst().isRead());

        var patch = new ScheduleUpdateRequest();
        patch.setScheduledDate("2027-01-01");
        patch.setScheduledTime("00:05");
        schedules.update(babyId, ownerId, created.id(), patch);
        assertTrue(schedules.list(babyId, ownerId, "2026-12-31", "2026-12-31").isEmpty());
        assertEquals(LocalTime.of(0, 5), schedules.get(babyId, ownerId, created.id()).scheduledTime());
        var updated = inbox.list(babyId, ownerId, 0, 1);
        assertEquals(1, updated.unreadCount());
        assertFalse(updated.hasNext());
        assertNotEquals(first.id(), updated.notifications().getFirst().id());
        assertEquals("2027-01-01 00:05 · 상담", updated.notifications().getFirst().body());
        assertEquals(0, inbox.markAllRead(babyId, ownerId).unreadCount());
        schedules.delete(babyId, ownerId, created.id());
        assertTrue(inbox.list(babyId, ownerId, 0, 1).notifications().isEmpty());
    }

    @Test
    void rejectsMismatchedScheduleAndRecipientEvenForSameAccount() {
        Long other = babies.createBaby(new BabyCreateRequest("둘째", LocalDate.of(2026, 2, 1)), ownerId).babyId();
        Long otherMember = members.findByBabyIdAndUserId(other, ownerId).orElseThrow().getId();
        Long scheduleId = schedules.create(babyId, ownerId,
                new ScheduleCreateRequest("상담", "2026-12-20", "12:30", null)).id();
        String sql = """
                INSERT INTO in_app_notifications (baby_id, recipient_member_id, schedule_id, event_type, created_at)
                VALUES (?, ?, ?, 'SCHEDULE_CREATED', CURRENT_TIMESTAMP)
                """;
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, babyId, otherMember, scheduleId));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, other, otherMember, scheduleId));
        assertEquals(0, inbox.unreadCount(other, ownerId).unreadCount());
    }
}
