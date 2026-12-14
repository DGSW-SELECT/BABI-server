package com.select.domain.handover.service;

import com.select.domain.care.entity.FeedingType;
import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class HandoverStatisticsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final Clock NOON_IN_SEOUL = Clock.fixed(Instant.parse("2026-12-14T03:00:00Z"), ZoneOffset.UTC);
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
        records = new DatabaseDailyCareRecordProvider(new HandoverStatisticsRepository(jdbc), NOON_IN_SEOUL);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void sumsSecondsBeforeConvertingToMinutesAndClipsAtMidnight() {
        jdbc.update("""
                INSERT INTO sleep_records VALUES
                    (1, '2026-12-13 22:00:00', '2026-12-14 00:00:00'),
                    (1, '2026-12-13 23:58:00', '2026-12-14 00:00:40'),
                    (1, '2026-12-14 09:00:00', '2026-12-14 09:00:40'),
                    (2, '2026-12-14 10:00:00', '2026-12-14 11:00:00')
                """);
        DailyReportFacts facts = records.findToday(1L, TODAY);
        assertEquals(2, facts.completedSleepCount());
        assertEquals(1, facts.completedSleepMinutes());
    }

    @Test
    void countsOverlappingRecordsButSumsCoveredTimeOnlyOnce() {
        jdbc.update("""
                INSERT INTO sleep_records VALUES
                    (1, '2026-12-14 09:30:00', '2026-12-14 10:30:00'),
                    (1, '2026-12-14 09:05:00', '2026-12-14 09:15:00'),
                    (1, '2026-12-14 09:00:00', '2026-12-14 10:00:00')
                """);
        jdbc.update("INSERT INTO feeding_records VALUES (1, '2026-12-14 08:30:00', 'FORMULA', 120)");
        jdbc.update("INSERT INTO temperature_records VALUES (1, '2026-12-14 08:35:00', 36.6)");
        jdbc.update("INSERT INTO diaper_records VALUES (1, '2026-12-14 08:36:00')");
        jdbc.update("INSERT INTO cry_records VALUES (1, '2026-12-14 08:37:00')");
        assertEquals(new DailyReportFacts(TODAY, 1, 1, 120, 3, 0, 90,
                1, 36.6, 36.6, 36.6, 1, 1), records.findToday(1L, TODAY));
    }

    @Test
    void separatesOngoingSleepAtSeoulNoonAndIgnoresFutureStarts() {
        jdbc.update("""
                INSERT INTO sleep_records VALUES
                    (1, '2026-12-14 11:45:00', '2026-12-14 12:00:00'),
                    (1, '2026-12-14 12:00:00', NULL),
                    (1, '2026-12-14 11:50:00', '2026-12-14 13:00:00'),
                    (2, '2026-12-14 12:00:01', NULL),
                    (2, '2026-12-14 12:01:00', '2026-12-14 12:20:00')
                """);
        DailyReportFacts facts = records.findToday(1L, TODAY);
        assertEquals(1, facts.completedSleepCount());
        assertEquals(15, facts.completedSleepMinutes());
        assertEquals(2, facts.ongoingSleepCount());
        assertFalse(records.findToday(2L, TODAY).hasRecords());
    }

    @Test
    void limitsFeedingToRequestedTypeBabyAndDayAndKeepsUnmeasuredCounts() {
        jdbc.update("""
                INSERT INTO feeding_records VALUES
                    (1, '2026-12-13 23:59:59', 'FORMULA', 100),
                    (1, '2026-12-14 00:00:00', 'FORMULA', 120),
                    (1, '2026-12-14 08:00:00', 'FORMULA', NULL),
                    (1, '2026-12-14 08:01:00', 'FORMULA', 30),
                    (1, '2026-12-14 08:02:00', 'BREAST_MILK', NULL),
                    (1, '2026-12-14 08:03:00', NULL, 40),
                    (2, '2026-12-14 08:04:00', 'FORMULA', 60),
                    (1, '2026-12-15 00:00:00', 'FORMULA', 100)
                """);
        assertEquals(new DailyReportFacts(TODAY, 5, 3, 190, 0, 0, 0, 0, null, null, null, 0, 0),
                records.findToday(1L, TODAY));
        assertEquals(new DailyReportFacts(TODAY, 3, 2, 150, 0, 0, 0, 0, null, null, null, 0, 0),
                records.findFeeding(1L, TODAY, FeedingType.FORMULA));
        assertEquals(new DailyReportFacts(TODAY, 1, 0, 0, 0, 0, 0, 0, null, null, null, 0, 0),
                records.findFeeding(1L, TODAY, FeedingType.BREAST_MILK));
        assertFalse(records.findFeeding(1L, TODAY, FeedingType.BABY_FOOD).hasRecords());
    }

    @Test
    void fakeUsesOnlyFormulaForItsTwoFeedings() {
        var fake = new FakeDailyCareRecordProvider();
        assertEquals(new DailyReportFacts(TODAY, 2, 2, 240, 0, 0, 0, 0, null, null, null, 0, 0),
                fake.findFeeding(1L, TODAY, FeedingType.FORMULA));
        assertFalse(fake.findFeeding(1L, TODAY, FeedingType.BREAST_MILK).hasRecords());
    }
}
