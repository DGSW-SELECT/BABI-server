package com.select.domain.baby.request;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.entity.BabyFeature.Level;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record BabyMemberPermissionsRequest(
        @NotNull Map<BabyFeature, @NotNull Level> permissions
) {
}
