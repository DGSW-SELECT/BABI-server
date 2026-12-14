package com.select.domain.handover.repository;

import com.select.domain.care.entity.FeedingType;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Repository
public class HandoverStatisticsRepository {

    private final JdbcTemplate jdbc;

    public HandoverStatisticsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DailyReportFacts findDailyFacts(Long babyId, LocalDate date, LocalDateTime now) {
        // DATETIME은 육아 기록 저장과 같은 LocalDateTime으로 비교한다. Timestamp는 JDBC 시간대에 따라 자정이 이동한다.
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        DailyReportFacts feeding = findFeeding(babyId, date, null);
        SleepTotals sleep = findSleep(babyId, date, now);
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

    public DailyReportFacts findFeeding(Long babyId, LocalDate date, FeedingType type) {
        String filter = type == null ? null : type.name();
        return jdbc.queryForObject("""
                SELECT COUNT(*), COUNT(amount_ml), COALESCE(SUM(amount_ml), 0)
                FROM feeding_records
                WHERE baby_id = ? AND occurred_at >= ? AND occurred_at < ?
                  AND (? IS NULL OR feeding_type = ?)
                """, (rs, row) -> new DailyReportFacts(date, rs.getLong(1), rs.getLong(2), rs.getLong(3),
                        0, 0, 0, 0, null, null, null, 0, 0),
                babyId, date.atStartOfDay(), date.plusDays(1).atStartOfDay(), filter, filter);
    }

    private SleepTotals findSleep(Long babyId, LocalDate date, LocalDateTime now) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        ResultSetExtractor<SleepTotals> totals = rs -> summarizeSleep(rs, start, end, now);
        return jdbc.query("""
                SELECT sleep_start_at, sleep_end_at
                FROM sleep_records
                WHERE baby_id = ? AND sleep_start_at < ? AND sleep_start_at <= ?
                  AND (sleep_end_at IS NULL OR sleep_end_at > ?)
                ORDER BY sleep_start_at
                """, totals, babyId, end, now, start);
    }

    private SleepTotals summarizeSleep(ResultSet rs, LocalDateTime start, LocalDateTime end, LocalDateTime now)
            throws SQLException {
        long completed = 0;
        long ongoing = 0;
        Duration total = Duration.ZERO;
        LocalDateTime coveredUntil = start;
        while (rs.next()) {
            LocalDateTime to = rs.getObject("sleep_end_at", LocalDateTime.class);
            if (to == null || to.isAfter(now)) {
                ongoing++;
                continue;
            }
            completed++;
            // 기록 건수는 유지하되, 자정 이전이나 앞 기록에 이미 포함된 시간은 더하지 않는다.
            LocalDateTime from = rs.getObject("sleep_start_at", LocalDateTime.class);
            if (from.isBefore(coveredUntil)) {
                from = coveredUntil;
            }
            if (to.isAfter(end)) {
                to = end;
            }
            if (to.isAfter(from)) {
                total = total.plus(Duration.between(from, to));
                coveredUntil = to;
            }
        }
        return new SleepTotals(completed, ongoing, total.toMinutes());
    }

    private record SleepTotals(long completedCount, long ongoingCount, long completedMinutes) {
    }
}
