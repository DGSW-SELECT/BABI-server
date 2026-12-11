package com.select.domain.baby.controller;

import com.select.domain.baby.request.BabyMemberPermissionsRequest;
import com.select.domain.baby.response.BabyMemberPermissionsResponse;
import com.select.domain.baby.service.BabyMemberPermissionService;
import com.select.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/babies/{babyId}/members/{userId}/permissions")
public class BabyMemberPermissionController {
    private final BabyMemberPermissionService service;

    @GetMapping
    public ApiResponse<BabyMemberPermissionsResponse> get(@PathVariable Long babyId, @PathVariable Long userId,
                                                         @AuthenticationPrincipal String principal) {
        return ApiResponse.success("보호자 권한을 조회했습니다.", service.get(babyId, Long.valueOf(principal), userId));
    }

    @PutMapping
    public ApiResponse<BabyMemberPermissionsResponse> replace(@PathVariable Long babyId, @PathVariable Long userId,
                                                             @AuthenticationPrincipal String principal,
                                                             @Valid @RequestBody BabyMemberPermissionsRequest request) {
        return ApiResponse.success("보호자 권한을 저장했습니다.",
                service.replace(babyId, Long.valueOf(principal), userId, request.permissions()));
    }
}
