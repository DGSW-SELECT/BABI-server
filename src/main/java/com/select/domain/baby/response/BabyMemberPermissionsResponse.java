package com.select.domain.baby.response;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.entity.BabyRole;

import java.util.Map;

public record BabyMemberPermissionsResponse(
        Long userId,
        BabyRole role,
        boolean managed,
        Map<BabyFeature, FeatureAccess> permissions
) {
    public record FeatureAccess(boolean read, boolean write) {
    }
}
