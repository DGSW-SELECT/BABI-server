package com.select.domain.user.service;

import com.select.domain.baby.entity.BabyMember;
import com.select.domain.baby.entity.BabyRole;
import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.baby.request.BabyCreateRequest;
import com.select.domain.baby.service.BabyService;
import com.select.domain.care.entity.CareRecordType;
import com.select.domain.care.repository.CareRecordRepository;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.support.IsolatedMySqlProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "BABI_ISOLATED_MYSQL_TEST", matches = "enabled")
@SpringBootTest
class AccountPurgeMySqlIntegrationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 12, 0);
    private static final LocalDateTime CUTOFF = NOW.minusDays(7);

    @Autowired private AccountPurgeService purge;
    @Autowired private UserRepository users;
    @Autowired private BabyRepository babies;
    @Autowired private BabyMemberRepository members;
    @Autowired private BabyService babyService;
    @Autowired private CareRecordRepository records;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private AccountLifecycleService lifecycle;
    @Autowired private PasswordEncoder passwords;
    @MockitoBean private WithdrawalRateLimiter withdrawalRateLimiter;

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        IsolatedMySqlProperties.register(registry);
    }

    @Test
    void usesTheWithdrawalTimestampWrittenByTheApplication() {
        String password = "test-password";
        long owner = users.saveAndFlush(new User(
                UUID.randomUUID() + "@example.invalid", passwords.encode(password), "보호자")).getId();
        long babyId = createBaby(owner);

        lifecycle.withdraw(owner, password);
        LocalDateTime nearExpiry = LocalDateTime.now().plusDays(7);

        purge.purgeExpired(nearExpiry.minusMinutes(1));
        assertTrue(users.existsById(owner));
        assertTrue(babies.existsById(babyId));

        purge.purgeExpired(nearExpiry.plusMinutes(1));
        assertFalse(users.existsById(owner));
        assertFalse(babies.existsById(babyId));
    }

    @Test
    void deletesUnsharedBabyAndRelatedDataAfterSevenDays() {
        long owner = createUser();
        long babyId = createBaby(owner);
        long memberId = members.findByBabyIdAndUserId(babyId, owner).orElseThrow().getId();
        long recordId = insertVoiceAndFeedingRecord(babyId, memberId);
        jdbc.update("INSERT INTO baby_photos (baby_id, image_data) VALUES (?, ?)", babyId, new byte[] {1});
        jdbc.update("INSERT INTO growth_records (baby_id, author_member_id, measured_date, height_cm) VALUES (?, ?, ?, 80)",
                babyId, memberId, NOW.toLocalDate());
        jdbc.update("INSERT INTO family_invitations (baby_id, inviter_user_id, invited_user_id) VALUES (?, ?, ?)",
                babyId, owner, createUser());
        jdbc.update("INSERT INTO allocated_baby_invitation_codes (code) VALUES ('PURGE1')");
        jdbc.update("""
                INSERT INTO baby_invitation_codes (baby_id, code, role, created_by_member_id, expires_at)
                VALUES (?, 'PURGE1', 'GUARDIAN', ?, ?)
                """, babyId, memberId, NOW);
        withdraw(owner, CUTOFF);

        purge.purgeExpired(NOW.minusSeconds(1));

        assertTrue(users.existsById(owner));
        assertTrue(babies.existsById(babyId));
        assertTrue(records.findById(babyId, CareRecordType.FEEDING, recordId).isPresent());

        purge.purgeExpired(NOW);
        purge.purgeExpired(NOW);

        assertFalse(users.existsById(owner));
        assertFalse(babies.existsById(babyId));
        assertFalse(members.existsById(memberId));
        assertTrue(records.findById(babyId, CareRecordType.FEEDING, recordId).isEmpty());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM allocated_baby_invitation_codes WHERE code = 'PURGE1'", Integer.class));
    }

    @Test
    void deletesWithdrawnAccountButPreservesFamilyAccessAndRecordAttribution() {
        long oldOwner = createUser();
        long newOwner = createUser();
        long babyId = createBaby(oldOwner);
        long oldMember = members.findByBabyIdAndUserId(babyId, oldOwner).orElseThrow().getId();
        members.saveAndFlush(new BabyMember(babyId, newOwner, BabyRole.GUARDIAN));
        babyService.transferOwnership(babyId, oldOwner, newOwner);
        long recordId = insertVoiceAndFeedingRecord(babyId, oldMember);
        withdraw(oldOwner, CUTOFF);

        purge.purgeExpired(NOW);

        assertFalse(users.existsById(oldOwner));
        assertTrue(users.existsById(newOwner));
        assertEquals(babyId, babyService.getBaby(babyId, newOwner).babyId());
        assertNull(babies.findById(babyId).orElseThrow().getCreatedByUserId());
        assertNull(members.findById(oldMember).orElseThrow().getUserId());
        assertFalse(members.existsByBabyIdAndUserId(babyId, oldOwner));
        var record = records.findById(babyId, CareRecordType.FEEDING, recordId).orElseThrow();
        assertEquals(oldMember, record.authorMemberId());
        assertEquals("탈퇴한 사용자", record.authorNickname());
    }

    @Test
    void babyRetentionStartsWhenTheLastMemberIsRemoved() {
        long firstOwner = createUser();
        long lastOwner = createUser();
        long babyId = createBaby(firstOwner);
        members.saveAndFlush(new BabyMember(babyId, lastOwner, BabyRole.GUARDIAN));
        babyService.transferOwnership(babyId, firstOwner, lastOwner);
        withdraw(firstOwner, CUTOFF.minusDays(1));
        withdraw(lastOwner, CUTOFF.plusDays(1));

        purge.purgeExpired(NOW);

        assertFalse(users.existsById(firstOwner));
        assertTrue(users.existsById(lastOwner));
        assertTrue(babies.existsById(babyId));

        purge.purgeExpired(NOW.plusDays(1));

        assertFalse(users.existsById(lastOwner));
        assertFalse(babies.existsById(babyId));
    }

    private long createUser() {
        return users.saveAndFlush(new User(UUID.randomUUID() + "@example.invalid", "test-hash", "테스트")).getId();
    }

    private long createBaby(long ownerId) {
        return babyService.createBaby(new BabyCreateRequest("테스트 아기", LocalDate.of(2026, 1, 1)), ownerId).babyId();
    }

    private long insertVoiceAndFeedingRecord(long babyId, long memberId) {
        jdbc.update("""
                INSERT INTO voice_inputs (baby_id, baby_member_id, transcript, parse_status)
                VALUES (?, ?, '분유 120ml', 'COMPLETED')
                """, babyId, memberId);
        Long voiceId = jdbc.queryForObject("SELECT id FROM voice_inputs WHERE baby_id = ?", Long.class, babyId);
        jdbc.update("""
                INSERT INTO feeding_records (baby_id, author_member_id, voice_input_id, feeding_type, amount_ml, occurred_at)
                VALUES (?, ?, ?, 'FORMULA', 120, ?)
                """, babyId, memberId, voiceId, NOW);
        return jdbc.queryForObject("SELECT id FROM feeding_records WHERE baby_id = ?", Long.class, babyId);
    }

    private void withdraw(long userId, LocalDateTime withdrawnAt) {
        Timestamp timestamp = Timestamp.valueOf(withdrawnAt);
        jdbc.update("UPDATE baby_members SET removed_at = ? WHERE user_id = ?", timestamp, userId);
        jdbc.update("UPDATE users SET status = 'WITHDRAWN', withdrawn_at = ?, email = ?, nickname = ?, password_hash = '!' WHERE id = ?",
                timestamp, "withdrawn-" + userId + "@deleted.invalid", "탈퇴한 사용자", userId);
    }
}
