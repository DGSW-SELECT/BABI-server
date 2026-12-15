package com.select.domain.schedule;

import com.select.global.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/babies/{babyId}/schedules")
public class ScheduleController {
    private final ScheduleService service;

    public ScheduleController(ScheduleService service) { this.service = service; }

    public record CreateRequest(@NotBlank @Size(max = 100) String title,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}") String scheduledDate,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}") String scheduledTime,
            @Size(max = 500) String memo) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ScheduleRepository.Schedule> create(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @Valid @RequestBody CreateRequest request) {
        return ApiResponse.success("일정을 등록했습니다.", service.create(babyId, Long.valueOf(userId), request));
    }

    @GetMapping
    public ApiResponse<List<ScheduleRepository.Schedule>> list(@PathVariable Long babyId,
            @AuthenticationPrincipal String userId, @RequestParam String from, @RequestParam String to) {
        return ApiResponse.success("일정을 조회했습니다.", service.list(babyId, Long.valueOf(userId), from, to));
    }
}
