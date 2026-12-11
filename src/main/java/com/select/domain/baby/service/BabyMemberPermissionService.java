package com.select.domain.baby.service;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.entity.BabyMember;
import com.select.domain.baby.entity.BabyPermission;
import com.select.domain.baby.entity.BabyRole;
import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.repository.BabyPermissionRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.baby.response.BabyMemberPermissionsResponse;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BabyMemberPermissionService {
    private static final Set<String> MANAGED_CODES = managedCodes();

    private final BabyRepository babies;
    private final BabyMemberRepository members;
    private final BabyPermissionRepository permissions;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public BabyMemberPermissionsResponse get(Long babyId, Long ownerId, Long targetUserId) {
        requireOwner(babyId, ownerId);
        BabyMember target = requireActiveMember(babyId, targetUserId);
        return describe(target, permissions.findCodes(babyId, target.getId()));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BabyMemberPermissionsResponse replace(Long babyId, Long ownerId, Long targetUserId,
                                                  Map<BabyFeature, BabyFeature.Level> levels) {
        requireOwner(babyId, ownerId);
        babies.findByIdForUpdate(babyId).orElseThrow(() -> new BusinessException(ErrorCode.BABY_NOT_FOUND));
        requireOwner(babyId, ownerId);
        BabyMember target = requireActiveMember(babyId, targetUserId);
        if (target.getRole() == BabyRole.OWNER) {
            throw new AccessDeniedException("관리자의 권한은 변경할 수 없습니다.");
        }
        if (levels == null || levels.size() != BabyFeature.values().length) {
            throw new BusinessException(ErrorCode.REQUEST_ERROR);
        }

        Set<String> codes = new HashSet<>();
        codes.add(BabyPermission.FEATURES_MANAGED);
        for (BabyFeature feature : BabyFeature.values()) {
            BabyFeature.Level level = levels.get(feature);
            if (level == null || (level == BabyFeature.Level.WRITE && target.getRole() == BabyRole.VIEWER)) {
                throw new BusinessException(ErrorCode.REQUEST_ERROR);
            }
            if (level != BabyFeature.Level.NONE) codes.add(feature.readPermission());
            if (level == BabyFeature.Level.WRITE) codes.add(feature.writePermission());
        }
        permissions.deleteCodes(babyId, target.getId(), MANAGED_CODES);
        permissions.saveAll(codes.stream().map(code -> new BabyPermission(babyId, target.getId(), code)).toList());
        return describe(target, codes);
    }

    private void requireOwner(Long babyId, Long userId) {
        if (!members.isActiveOwner(babyId, userId)) {
            throw new AccessDeniedException("아기 그룹 관리자만 권한을 관리할 수 있습니다.");
        }
    }

    private BabyMember requireActiveMember(Long babyId, Long userId) {
        return members.findByBabyIdAndUserId(babyId, userId)
                .filter(member -> users.findById(userId).filter(User::isActive).isPresent())
                .orElseThrow(() -> new BusinessException(ErrorCode.BABY_MEMBER_NOT_FOUND));
    }

    private static BabyMemberPermissionsResponse describe(BabyMember member, Set<String> codes) {
        boolean managed = codes.contains(BabyPermission.FEATURES_MANAGED);
        Map<BabyFeature, BabyMemberPermissionsResponse.FeatureAccess> features = new EnumMap<>(BabyFeature.class);
        for (BabyFeature feature : BabyFeature.values()) {
            boolean write = member.getRole() != BabyRole.VIEWER && allows(member, codes, managed, feature.writePermission());
            boolean read = allows(member, codes, managed, feature.readPermission());
            features.put(feature, new BabyMemberPermissionsResponse.FeatureAccess(read, write));
        }
        return new BabyMemberPermissionsResponse(member.getUserId(), member.getRole(), managed, features);
    }

    private static boolean allows(BabyMember member, Set<String> codes, boolean managed, String permission) {
        return member.getRole() == BabyRole.OWNER || codes.contains(permission)
                || (!managed && (codes.contains(BabyPermission.CARE_ALL)
                || BabyFeature.legacyMembershipAllows(permission) || codes.contains(BabyFeature.legacyPermission(permission))));
    }

    private static Set<String> managedCodes() {
        Set<String> codes = new HashSet<>();
        codes.add(BabyPermission.CARE_ALL);
        codes.add(BabyPermission.FEATURES_MANAGED);
        for (BabyFeature feature : BabyFeature.values()) {
            codes.add(feature.readPermission());
            codes.add(feature.writePermission());
        }
        return Set.copyOf(codes);
    }
}
