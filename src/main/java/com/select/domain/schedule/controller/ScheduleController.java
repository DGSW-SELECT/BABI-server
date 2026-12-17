package com.select.domain.schedule.controller;

import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.dto.request.ScheduleUpdateRequest;
import com.select.domain.schedule.dto.response.ScheduleResponse;
import com.select.domain.schedule.service.ScheduleService;
import com.select.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/babies/{babyId}/schedules")
public class ScheduleController {
    private final ScheduleService service;

    public ScheduleController(ScheduleService service) { this.service = service; }

    @Operation(summary = "일반 일정 등록")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ScheduleResponse> create(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @Valid @RequestBody ScheduleCreateRequest request) {
        return ApiResponse.success("일정을 등록했습니다.", service.create(babyId, Long.valueOf(userId), request));
    }

    @Operation(summary = "기간별 일반 일정 조회")
    @GetMapping
    public ApiResponse<List<ScheduleResponse>> list(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @RequestParam String from, @RequestParam String to) {
        return ApiResponse.success("일정을 조회했습니다.", service.list(babyId, Long.valueOf(userId), from, to));
    }

    @Operation(summary = "일반 일정 상세 조회")
    @GetMapping("/{scheduleId}")
    public ApiResponse<ScheduleResponse> get(@PathVariable Long babyId, @PathVariable Long scheduleId,
            @AuthenticationPrincipal String userId) {
        return ApiResponse.success("일정을 조회했습니다.", service.get(babyId, Long.valueOf(userId), scheduleId));
    }

    @Operation(summary = "일반 일정 부분 수정")
    @PatchMapping("/{scheduleId}")
    public ApiResponse<ScheduleResponse> update(@PathVariable Long babyId, @PathVariable Long scheduleId,
            @AuthenticationPrincipal String userId, @Valid @RequestBody ScheduleUpdateRequest request) {
        return ApiResponse.success("일정을 수정했습니다.",
                service.update(babyId, Long.valueOf(userId), scheduleId, request));
    }

    @Operation(summary = "일반 일정 삭제")
    @DeleteMapping("/{scheduleId}")
    public ApiResponse<Void> delete(@PathVariable Long babyId, @PathVariable Long scheduleId,
            @AuthenticationPrincipal String userId) {
        service.delete(babyId, Long.valueOf(userId), scheduleId);
        return ApiResponse.success("일정을 삭제했습니다.");
    }
}
