package com.select.domain.schedule.repository;

import com.select.domain.schedule.dto.response.ScheduleResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Repository
public class ScheduleRepository {
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ScheduleRepository(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public ScheduleResponse save(Long babyId, Long memberId, String title, LocalDate date, LocalTime time, String memo) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO baby_schedules
                        (baby_id, author_member_id, title, scheduled_date, scheduled_time, memo, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, new String[]{"id"});
            statement.setLong(1, babyId);
            statement.setLong(2, memberId);
            statement.setString(3, title);
            statement.setObject(4, date);
            statement.setObject(5, time);
            statement.setString(6, memo);
            statement.setObject(7, LocalDateTime.now(clock).withNano(0));
            return statement;
        }, keys);
        return findById(babyId, keys.getKey().longValue()).orElseThrow();
    }

    public Optional<ScheduleResponse> findById(Long babyId, Long scheduleId) {
        return jdbc.query("""
                SELECT id, baby_id, author_member_id, title, scheduled_date, scheduled_time, memo, created_at
                FROM baby_schedules
                WHERE baby_id = ? AND id = ?
                """, this::map, babyId, scheduleId).stream().findFirst();
    }

    public int update(Long babyId, Long scheduleId, String title, LocalDate date, LocalTime time, String memo) {
        return jdbc.update("""
                UPDATE baby_schedules
                   SET title = ?, scheduled_date = ?, scheduled_time = ?, memo = ?
                 WHERE baby_id = ? AND id = ?
                """, title, date, time, memo, babyId, scheduleId);
    }

    public int delete(Long babyId, Long scheduleId) {
        return jdbc.update("DELETE FROM baby_schedules WHERE baby_id = ? AND id = ?", babyId, scheduleId);
    }

    public List<ScheduleResponse> find(Long babyId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT id, baby_id, author_member_id, title, scheduled_date, scheduled_time, memo, created_at
                FROM baby_schedules
                WHERE baby_id = ? AND scheduled_date BETWEEN ? AND ?
                ORDER BY scheduled_date, scheduled_time, id
                """,
                this::map, babyId, from, to);
    }

    private ScheduleResponse map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new ScheduleResponse(rs.getLong("id"), rs.getLong("baby_id"), rs.getLong("author_member_id"),
                rs.getString("title"), rs.getObject("scheduled_date", LocalDate.class),
                rs.getObject("scheduled_time", LocalTime.class), rs.getString("memo"),
                rs.getObject("created_at", LocalDateTime.class));
    }
}
