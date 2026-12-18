package com.select.domain.handover.repository;

import com.select.domain.handover.dto.HandoverQuestionRecords.Cry;
import com.select.domain.handover.dto.HandoverQuestionRecords.Feeding;
import com.select.domain.handover.dto.HandoverQuestionRecords.Sleep;
import com.select.domain.handover.dto.HandoverQuestionRecords.Temperature;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class HandoverStatisticsRepository {

    private final JdbcTemplate jdbc;

    public HandoverStatisticsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Temperature> findTemperatures(Long babyId, LocalDate date) {
        return jdbc.query("""
                SELECT measured_at, temperature_celsius
                FROM temperature_records
                WHERE baby_id = ? AND measured_at >= ? AND measured_at < ?
                ORDER BY measured_at, id
                """, (rs, row) -> new Temperature(rs.getObject("measured_at", LocalDateTime.class).toLocalTime(),
                        rs.getBigDecimal("temperature_celsius")),
                babyId, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    public List<Cry> findCries(Long babyId, LocalDate date) {
        return jdbc.query("""
                SELECT occurred_at, cry_type
                FROM cry_records
                WHERE baby_id = ? AND occurred_at >= ? AND occurred_at < ?
                ORDER BY occurred_at, id
                """, (rs, row) -> new Cry(rs.getObject("occurred_at", LocalDateTime.class).toLocalTime(),
                        rs.getString("cry_type")),
                babyId, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    public List<Sleep> findSleeps(Long babyId, LocalDate date) {
        return jdbc.query("""
                SELECT sleep_start_at, sleep_end_at
                FROM sleep_records
                WHERE baby_id = ? AND sleep_start_at < ?
                  AND (sleep_start_at >= ? OR sleep_end_at IS NULL OR sleep_end_at > ?)
                ORDER BY sleep_start_at, id
                """, (rs, row) -> new Sleep(rs.getObject("sleep_start_at", LocalDateTime.class),
                        rs.getObject("sleep_end_at", LocalDateTime.class)),
                babyId, date.plusDays(1).atStartOfDay(), date.atStartOfDay(), date.atStartOfDay());
    }

    public DailyReportFacts findDailyFacts(Long babyId, LocalDate date) {
        // DATETIME은 육아 기록 저장과 같은 LocalDateTime으로 비교한다. Timestamp는 JDBC 시간대에 따라 자정이 이동한다.
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        var feeding = jdbc.queryForObject("""
                SELECT COUNT(*), COUNT(amount_ml), COALESCE(SUM(amount_ml), 0)
                FROM feeding_records
                WHERE baby_id = ? AND occurred_at >= ? AND occurred_at < ?
                """, (rs, row) -> new FeedingTotals(rs.getLong(1), rs.getLong(2), rs.getLong(3)),
                babyId, start, end);
        var sleep = findSleep(babyId, start, end);
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS measurements, AVG(temperature_celsius) AS average_celsius,
                       MIN(temperature_celsius) AS min_celsius, MAX(temperature_celsius) AS max_celsius,
                       (SELECT COUNT(*) FROM diaper_records
                        WHERE baby_id = ? AND occurred_at >= ? AND occurred_at < ?) AS diapers,
                       (SELECT COUNT(*) FROM cry_records
                        WHERE baby_id = ? AND occurred_at >= ? AND occurred_at < ?) AS cries
                FROM temperature_records
                WHERE baby_id = ? AND measured_at >= ? AND measured_at < ?
                """, (rs, row) -> new DailyReportFacts(date,
                        feeding.feedingCount(), feeding.measuredFeedingCount(), feeding.totalFeedingMl(),
                        sleep.completedCount(), sleep.ongoingCount(), sleep.completedMinutes(),
                        rs.getLong("measurements"), rs.getObject("average_celsius", Double.class),
                        rs.getObject("min_celsius", Double.class), rs.getObject("max_celsius", Double.class),
                        rs.getLong("diapers"), rs.getLong("cries")),
                babyId, start, end, babyId, start, end, babyId, start, end);
    }

    public List<Feeding> findFeedings(Long babyId, LocalDate date) {
        return jdbc.query("""
                SELECT occurred_at, feeding_type, amount_ml
                FROM feeding_records
                WHERE baby_id = ? AND occurred_at >= ? AND occurred_at < ?
                ORDER BY occurred_at, id
                """, (rs, row) -> new Feeding(rs.getObject("occurred_at", LocalDateTime.class).toLocalTime(),
                rs.getString("feeding_type"), rs.getObject("amount_ml", Integer.class)),
                babyId, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
    }

    private SleepTotals findSleep(Long babyId, LocalDateTime start, LocalDateTime end) {
        return jdbc.query("""
                SELECT sleep_start_at, sleep_end_at
                FROM sleep_records
                WHERE baby_id = ? AND sleep_start_at < ?
                  AND (sleep_start_at >= ? OR sleep_end_at IS NULL OR sleep_end_at > ?)
                """, rs -> {
            long completed = 0;
            long ongoing = 0;
            long minutes = 0;
            while (rs.next()) {
                LocalDateTime to = rs.getObject("sleep_end_at", LocalDateTime.class);
                if (to == null) {
                    ongoing++;
                    continue;
                }
                // 기존 육아 기록과 동일하게 당일 구간을 기록별로 분 단위로 계산한다.
                LocalDateTime from = rs.getObject("sleep_start_at", LocalDateTime.class);
                Duration duration = Duration.between(from.isBefore(start) ? start : from, to.isAfter(end) ? end : to);
                completed++;
                minutes += Math.max(0, duration.toMinutes());
            }
            return new SleepTotals(completed, ongoing, minutes);
        }, babyId, end, start, start);
    }

    private record FeedingTotals(long feedingCount, long measuredFeedingCount, long totalFeedingMl) {
    }

    private record SleepTotals(long completedCount, long ongoingCount, long completedMinutes) {
    }
}
