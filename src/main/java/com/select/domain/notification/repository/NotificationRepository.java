package com.select.domain.notification.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Repository
public class NotificationRepository {
    private final JdbcTemplate jdbc;

    public NotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void saveForRecipients(Long babyId, Long scheduleId, List<Long> memberIds,
                                  String type, LocalDateTime createdAt) {
        if (memberIds.isEmpty()) return;
        jdbc.batchUpdate("""
                INSERT INTO in_app_notifications
                    (baby_id, recipient_member_id, schedule_id, event_type, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, memberIds, 100, (statement, memberId) -> {
            statement.setLong(1, babyId);
            statement.setLong(2, memberId);
            statement.setLong(3, scheduleId);
            statement.setString(4, type);
            statement.setObject(5, createdAt);
        });
    }

    public void deleteForSchedule(Long babyId, Long scheduleId) {
        jdbc.update("DELETE FROM in_app_notifications WHERE baby_id = ? AND schedule_id = ?",
                babyId, scheduleId);
    }

    public List<NotificationRow> find(Long babyId, Long memberId, int limit, long offset) {
        return jdbc.query("""
                SELECT n.id, n.schedule_id, n.event_type, n.created_at, n.read_at,
                       s.title, s.scheduled_date, s.scheduled_time
                FROM in_app_notifications n
                JOIN baby_schedules s ON s.baby_id = n.baby_id AND s.id = n.schedule_id
                WHERE n.baby_id = ? AND n.recipient_member_id = ?
                ORDER BY n.id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> new NotificationRow(
                rs.getLong("id"), rs.getLong("schedule_id"), rs.getString("event_type"),
                rs.getObject("created_at", LocalDateTime.class), rs.getObject("read_at") != null,
                rs.getString("title"), rs.getObject("scheduled_date", LocalDate.class),
                rs.getObject("scheduled_time", LocalTime.class)), babyId, memberId, limit, offset);
    }

    public long countUnread(Long babyId, Long memberId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM in_app_notifications
                WHERE baby_id = ? AND recipient_member_id = ? AND read_at IS NULL
                """, Long.class, babyId, memberId);
    }

    public boolean markRead(Long babyId, Long memberId, Long id, LocalDateTime time) {
        int changed = jdbc.update("""
                UPDATE in_app_notifications SET read_at = ?
                WHERE baby_id = ? AND recipient_member_id = ? AND id = ? AND read_at IS NULL
                """, time, babyId, memberId, id);
        // 이미 읽은 알림은 최초 읽은 시각을 유지한다.
        return changed == 1 || Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT COUNT(*) > 0 FROM in_app_notifications
                WHERE baby_id = ? AND recipient_member_id = ? AND id = ?
                """, Boolean.class, babyId, memberId, id));
    }

    public void markAllRead(Long babyId, Long memberId, LocalDateTime time) {
        jdbc.update("""
                UPDATE in_app_notifications SET read_at = ?
                WHERE baby_id = ? AND recipient_member_id = ? AND read_at IS NULL
                """, time, babyId, memberId);
    }

    public record NotificationRow(long id, Long scheduleId, String type, LocalDateTime createdAt,
                                  boolean read, String title, LocalDate date, LocalTime time) {
    }
}
