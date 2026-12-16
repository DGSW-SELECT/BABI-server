package com.select.domain.schedule.controller;

import com.select.domain.schedule.dto.request.ScheduleCreateRequest;
import com.select.domain.schedule.dto.response.ScheduleResponse;
import com.select.domain.schedule.service.ScheduleService;
import com.select.global.response.ApiResponse;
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

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ScheduleResponse> create(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @Valid @RequestBody ScheduleCreateRequest request) {
        return ApiResponse.success("일정을 등록했습니다.", service.create(babyId, Long.valueOf(userId), request));
    }

    @GetMapping
    public ApiResponse<List<ScheduleResponse>> list(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @RequestParam String from, @RequestParam String to) {
        return ApiResponse.success("일정을 조회했습니다.", service.list(babyId, Long.valueOf(userId), from, to));
    }
}
