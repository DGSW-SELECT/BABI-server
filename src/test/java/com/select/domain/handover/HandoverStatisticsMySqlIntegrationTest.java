package com.select.domain.handover;

import com.select.domain.baby.entity.Baby;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.handover.dto.HandoverQuestionRecords.Feeding;
import com.select.domain.handover.repository.HandoverStatisticsRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.support.IsolatedMySqlProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "BABI_ISOLATED_MYSQL_TEST", matches = "enabled")
@SpringBootTest
@Transactional
class HandoverStatisticsMySqlIntegrationTest {

    @Autowired private UserRepository users;
    @Autowired private BabyRepository babies;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private HandoverStatisticsRepository statistics;

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        IsolatedMySqlProperties.register(registry);
    }

    @Test
    void usesStoredCalendarDayForCards() {
        Long userId = users.saveAndFlush(new User(
                UUID.randomUUID() + "@example.invalid", "test-only-hash", "보호자")).getId();
        Long babyId = babies.saveAndFlush(Baby.builder().name("테스트 아기")
                .birthDate(LocalDate.of(2026, 1, 1)).createdByUserId(userId).build()).getId();
        LocalDate date = LocalDate.of(2026, 12, 14);

        // DATETIME 리터럴을 사용해 기록을 넣을 때의 JDBC 시간대 변환이 조회 오류를 감추지 않게 한다.
        jdbc.update("""
                INSERT INTO feeding_records (baby_id, occurred_at, feeding_type, amount_ml) VALUES
                (?, '2026-12-13 23:59:59', 'FORMULA', 100),
                (?, '2026-12-14 00:00:00', 'FORMULA', 80),
                (?, '2026-12-14 23:59:59', 'BREAST_MILK', 110),
                (?, '2026-12-15 00:00:00', 'FORMULA', 300)
                """, babyId, babyId, babyId, babyId);
        jdbc.update("""
                INSERT INTO sleep_records (baby_id, sleep_start_at, sleep_end_at) VALUES
                (?, '2026-12-13 23:45:00', '2026-12-14 00:15:00'),
                (?, '2026-12-14 21:00:00', '2026-12-14 21:45:00')
                """, babyId, babyId);
        jdbc.update("""
                INSERT INTO temperature_records (baby_id, measured_at, temperature_celsius) VALUES
                (?, '2026-12-13 23:59:59', 37.5), (?, '2026-12-14 22:00:00', 36.5)
                """, babyId, babyId);

        assertEquals(new DailyReportFacts(date, 2, 2, 190, 2, 0, 60, 1, 36.5, 36.5, 36.5, 0, 0),
                statistics.findDailyFacts(babyId, date));
        assertEquals(List.of(new Feeding(LocalTime.MIDNIGHT, "FORMULA", 80),
                        new Feeding(LocalTime.of(23, 59, 59), "BREAST_MILK", 110)),
                statistics.findFeedings(babyId, date));
    }
}
