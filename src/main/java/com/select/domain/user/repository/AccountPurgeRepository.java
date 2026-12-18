package com.select.domain.user.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class AccountPurgeRepository {

    // Require a withdrawn OWNER and give the last removed member a full retention period.
    // A missing user link means the withdrawn account has already been purged.
    private static final String ABANDONED_BABY = """
            EXISTS (
                SELECT 1 FROM baby_members m LEFT JOIN users u ON u.id = m.user_id
                WHERE m.baby_id = b.id AND m.role = 'OWNER' AND m.removed_at IS NOT NULL
                  AND (m.user_id IS NULL OR u.status = 'WITHDRAWN')
            )
            AND NOT EXISTS (
                SELECT 1 FROM baby_members m
                WHERE m.baby_id = b.id AND (m.removed_at IS NULL OR m.removed_at > ?)
            )
            """;

    // Delete children before the parent rows they reference, especially records before voice inputs.
    private static final List<String> BABY_DATA_TABLES = List.of(
            "feeding_records", "sleep_records", "temperature_records", "diaper_records", "cry_records",
            "growth_records", "handover_memos", "handoff_briefings", "daily_reports", "baby_vaccinations",
            "activity_recommendations", "baby_photos", "family_invitations", "baby_email_invitations",
            "baby_invitation_codes", "voice_inputs", "baby_permissions", "baby_members"
    );

    private final JdbcTemplate jdbc;

    public AccountPurgeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Long> findDueUserIds(long afterId, Timestamp cutoff, int limit) {
        return jdbc.queryForList("""
                SELECT id FROM users
                WHERE id > ? AND status = 'WITHDRAWN' AND withdrawn_at <= ?
                ORDER BY id LIMIT ?
                """, Long.class, afterId, cutoff, limit);
    }

    public Optional<String> findDueUserEmailForUpdate(long userId, Timestamp cutoff) {
        return jdbc.queryForList("""
                SELECT email FROM users
                WHERE id = ? AND status = 'WITHDRAWN' AND withdrawn_at <= ?
                FOR UPDATE
                """, String.class, userId, cutoff).stream().findFirst();
    }

    public List<Long> findDueBabyIds(long afterId, Timestamp cutoff, int limit) {
        return jdbc.queryForList(
                "SELECT b.id FROM babies b WHERE b.id > ? AND " + ABANDONED_BABY + " ORDER BY b.id LIMIT ?",
                Long.class, afterId, cutoff, limit);
    }

    public boolean isBabyDue(long babyId, Timestamp cutoff) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM babies b WHERE b.id = ? AND " + ABANDONED_BABY + ")",
                Boolean.class, babyId, cutoff));
    }

    public List<Long> findLinkedBabyIds(long userId) {
        return jdbc.queryForList("""
                SELECT id AS baby_id FROM babies WHERE created_by_user_id = ?
                UNION
                SELECT baby_id FROM baby_members WHERE user_id = ?
                ORDER BY baby_id
                """, Long.class, userId, userId);
    }

    public void deleteWithdrawnUser(long userId, String anonymizedEmail) {
        jdbc.update("DELETE FROM user_profile_photos WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM family_invitations WHERE inviter_user_id = ? OR invited_user_id = ?", userId, userId);
        jdbc.update("DELETE FROM baby_email_invitations WHERE accepted_user_id = ? OR invited_email = ?",
                userId, anonymizedEmail);

        // Keep historical member IDs referenced by the remaining family's shared records.
        jdbc.update("UPDATE baby_members SET user_id = NULL WHERE user_id = ? AND removed_at IS NOT NULL", userId);
        jdbc.update("UPDATE babies SET created_by_user_id = NULL WHERE created_by_user_id = ?", userId);
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
    }

    public void deleteAbandonedBaby(long babyId) {
        for (String table : BABY_DATA_TABLES) {
            jdbc.update("DELETE FROM " + table + " WHERE baby_id = ?", babyId);
        }
        // The allocation ledger prevents reuse of issued invitation codes.
        jdbc.update("DELETE FROM babies WHERE id = ?", babyId);
    }
}
