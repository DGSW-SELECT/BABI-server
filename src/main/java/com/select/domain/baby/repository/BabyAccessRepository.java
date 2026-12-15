package com.select.domain.baby.repository;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.entity.BabyPermission;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class BabyAccessRepository {

    private static final String ACCESS_CONDITION = """
            AND (? = FALSE OR bm.role <> 'VIEWER')
            AND (bm.role = 'OWNER' OR (
                EXISTS (
                    SELECT 1 FROM baby_permissions bp
                    WHERE bp.baby_id = bm.baby_id AND bp.baby_member_id = bm.id AND bp.permission = ?
                )
                AND (? IS NULL OR EXISTS (
                    SELECT 1 FROM baby_permissions bp
                    WHERE bp.baby_id = bm.baby_id AND bp.baby_member_id = bm.id AND bp.permission = ?
                ))
            ) OR (
                NOT EXISTS (
                    SELECT 1 FROM baby_permissions bp
                    WHERE bp.baby_id = bm.baby_id AND bp.baby_member_id = bm.id AND bp.permission = ?
                )
                AND (? = TRUE OR EXISTS (
                    SELECT 1 FROM baby_permissions bp
                    WHERE bp.baby_id = bm.baby_id AND bp.baby_member_id = bm.id
                      AND bp.permission IN ('CARE_ALL', ?)
                ))
            ))
            """;

    private final JdbcTemplate jdbcTemplate;

    public BabyAccessRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean hasAccess(Long userId, Long babyId) {
        return findMemberId(userId, babyId, BabyFeature.REPORT.readPermission(), false).isPresent();
    }

    public boolean hasWriteAccess(Long userId, Long babyId) {
        return findMemberId(userId, babyId, BabyFeature.REPORT.writePermission(), true).isPresent();
    }

    public Optional<Long> findMemberId(Long userId, Long babyId, String permission, boolean writing) {
        return findMemberId(userId, babyId, permission, writing, null);
    }

    public Optional<Long> findMemberId(Long userId, Long babyId, String permission, boolean writing,
                                       String additionalManagedPermission) {
        return jdbcTemplate.query("""
                SELECT bm.id
                FROM active_baby_members bm
                JOIN users u ON u.id = bm.user_id
                WHERE bm.baby_id = ? AND bm.user_id = ? AND u.status = 'ACTIVE'
                """ + ACCESS_CONDITION, (rs, row) -> rs.getLong("id"),
                babyId, userId, writing, permission, additionalManagedPermission, additionalManagedPermission,
                BabyPermission.FEATURES_MANAGED, BabyFeature.legacyMembershipAllows(permission),
                BabyFeature.legacyPermission(permission)).stream().findFirst();
    }

    public List<Long> findReaderMemberIds(Long babyId, BabyFeature feature) {
        String permission = feature.readPermission();
        return jdbcTemplate.query("""
                SELECT bm.id
                FROM active_baby_members bm
                JOIN users u ON u.id = bm.user_id
                WHERE bm.baby_id = ? AND u.status = 'ACTIVE'
                """ + ACCESS_CONDITION + " ORDER BY bm.id",
                (rs, row) -> rs.getLong("id"), babyId, false, permission, null, null,
                BabyPermission.FEATURES_MANAGED, BabyFeature.legacyMembershipAllows(permission),
                BabyFeature.legacyPermission(permission));
    }

    public boolean isActiveMember(Long userId, Long babyId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) > 0 FROM active_baby_members bm
                JOIN users u ON u.id = bm.user_id
                WHERE bm.baby_id = ? AND bm.user_id = ? AND u.status = 'ACTIVE'
                """, Boolean.class, babyId, userId));
    }

    public List<BabyMemberAccess> findAccessibleMembers(Long userId, String permission, boolean writing) {
        return jdbcTemplate.query("""
                SELECT bm.baby_id, bm.id
                FROM active_baby_members bm
                JOIN users u ON u.id = bm.user_id
                WHERE bm.user_id = ? AND u.status = 'ACTIVE'
                """ + ACCESS_CONDITION + " ORDER BY bm.baby_id",
                (rs, row) -> new BabyMemberAccess(rs.getLong("baby_id"), rs.getLong("id")),
                userId, writing, permission, null, null, BabyPermission.FEATURES_MANAGED,
                BabyFeature.legacyMembershipAllows(permission), BabyFeature.legacyPermission(permission));
    }

    public record BabyMemberAccess(Long babyId, Long memberId) {
    }
}
