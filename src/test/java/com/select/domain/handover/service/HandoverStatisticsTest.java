package com.select.domain.handover.service;

import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HandoverStatisticsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private EmbeddedDatabase database;
    private JdbcTemplate jdbc;
    private DailyCareRecordProvider records;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        jdbc = new JdbcTemplate(database);
        jdbc.execute("SET MODE MySQL");
        jdbc.execute("CREATE TABLE sleep_records(baby_id BIGINT, sleep_start_at DATETIME, sleep_end_at DATETIME)");
        jdbc.execute("CREATE TABLE feeding_records(baby_id BIGINT, occurred_at DATETIME, feeding_type VARCHAR(30), amount_ml INT)");
        jdbc.execute("CREATE TABLE temperature_records(baby_id BIGINT, measured_at DATETIME, temperature_celsius DECIMAL(4,1))");
        jdbc.execute("CREATE TABLE diaper_records(baby_id BIGINT, occurred_at DATETIME)");
        jdbc.execute("CREATE TABLE cry_records(baby_id BIGINT, occurred_at DATETIME)");
        records = new DatabaseDailyCareRecordProvider(new HandoverStatisticsRepository(jdbc));
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void matchesExistingCareAggregationWithinTheSelectedBabysDay() {
        jdbc.update("""
                INSERT INTO feeding_records VALUES
                    (1, '2026-12-13 23:59:59', 'FORMULA', 100),
                    (1, '2026-12-14 00:00:00', 'FORMULA', 80),
                    (1, '2026-12-14 08:00:00', 'BREAST_MILK', 100),
                    (1, '2026-12-14 23:59:59', NULL, NULL),
                    (2, '2026-12-14 08:01:00', 'FORMULA', 60),
                    (1, '2026-12-15 00:00:00', 'FORMULA', 100)
                """);
        jdbc.update("""
                INSERT INTO sleep_records VALUES
                    (1, '2026-12-13 23:30:00', '2026-12-14 00:15:00'),
                    (1, '2026-12-14 00:10:00', '2026-12-14 00:20:40'),
                    (1, '2026-12-14 10:00:00', '2026-12-14 10:00:40'),
                    (1, '2026-12-14 23:59:59', NULL),
                    (2, '2026-12-14 09:00:00', '2026-12-14 10:00:00')
                """);
        jdbc.update("INSERT INTO temperature_records VALUES (1, '2026-12-14 08:35:00', 36.6)");
        jdbc.update("INSERT INTO diaper_records VALUES (1, '2026-12-14 08:36:00')");
        jdbc.update("INSERT INTO cry_records VALUES (1, '2026-12-14 08:37:00')");
        assertEquals(new DailyReportFacts(TODAY, 3, 2, 180, 3, 1, 25, 1, 36.6, 36.6, 36.6, 1, 1),
                records.findToday(1L, TODAY));
    }
}
