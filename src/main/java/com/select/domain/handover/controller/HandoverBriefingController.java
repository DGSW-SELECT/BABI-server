package com.select.domain.handover.controller;

import com.select.domain.handover.dto.request.HandoverQuestionRequest;
import com.select.domain.handover.dto.response.HandoverBriefingResponse;
import com.select.domain.handover.dto.response.HandoverQuestionResponse;
import com.select.domain.handover.service.HandoverBriefingService;
import com.select.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/babi/api/babies/{babyId}/handover-briefings")
public class HandoverBriefingController {

    private final HandoverBriefingService handoverBriefingService;

    public HandoverBriefingController(HandoverBriefingService handoverBriefingService) {
        this.handoverBriefingService = handoverBriefingService;
    }

    @PostMapping
    public ApiResponse<HandoverBriefingResponse> createBriefing(
            @PathVariable Long babyId,
            @RequestAttribute("userId") String userId
    ) {
        HandoverBriefingResponse response =
                handoverBriefingService.createBriefing(Long.valueOf(userId), babyId);

        return new ApiResponse<>(true, "인수인계 브리핑이 생성되었습니다.", response);
    }

    @PostMapping("/questions")
    @Operation(summary = "인수인계 질문", description = "서울 기준 오늘의 항목별 수치는 기록에서 직접 답하고, 전체 요약을 요청하면 AI가 정리합니다.")
    public ApiResponse<HandoverQuestionResponse> askQuestion(
            @PathVariable Long babyId,
            @RequestAttribute("userId") String userId,
            @Valid @RequestBody HandoverQuestionRequest request
    ) {
        HandoverQuestionResponse response =
                handoverBriefingService.answerQuestion(Long.valueOf(userId), babyId, request.question());
        return ApiResponse.success("인수인계 질문에 답변했습니다.", response);
    }

    @GetMapping("/latest")
    @Operation(summary = "최신 인수인계 브리핑 조회",
            description = "오늘 전달본이 없으면 권한에 따라 오늘 기록을 미리 보여 줍니다. 이전 전달본은 날짜를 표시하며, 조회 시 AI 호출이나 저장은 하지 않습니다.")
    public ApiResponse<HandoverBriefingResponse> getLatestBriefing(
            @PathVariable Long babyId,
            @RequestAttribute("userId") String userId
    ) {
        HandoverBriefingResponse response =
                handoverBriefingService.getLatestBriefing(Long.valueOf(userId), babyId);

        return ApiResponse.success("인수인계 내용을 조회했습니다.", response);
    }
}
