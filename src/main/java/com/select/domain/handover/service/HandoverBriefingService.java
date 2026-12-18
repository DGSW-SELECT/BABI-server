package com.select.domain.handover.service;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.handover.dto.HandoverQuestionRecords;
import com.select.domain.handover.dto.response.HandoverBriefingResponse;
import com.select.domain.handover.dto.response.HandoverQuestionResponse;
import com.select.domain.handover.entity.HandoverBriefing;
import com.select.domain.handover.exception.HandoverBriefingNotFoundException;
import com.select.domain.handover.exception.HandoverBriefingGenerationException;
import com.select.domain.handover.exception.NoDailyCareRecordException;
import com.select.domain.handover.repository.HandoverBriefingRepository;
import com.select.domain.handover.service.HandoverQuestionFocus.Focus;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.report.dto.response.DailyReportFacts;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Slf4j
@Service
public class HandoverBriefingService {

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    private final HandoverBriefingRepository handoverBriefingRepository;
    private final DailyCareRecordProvider dailyCareRecordProvider;
    private final HandoverBriefingGenerator handoverBriefingGenerator;
    private final BabyAccessRepository babyAccessRepository;
    private final BabyRepository babyRepository;
    private final TransactionTemplate transactions;

    public HandoverBriefingService(
            HandoverBriefingRepository handoverBriefingRepository,
            DailyCareRecordProvider dailyCareRecordProvider,
            HandoverBriefingGenerator handoverBriefingGenerator,
            BabyAccessRepository babyAccessRepository,
            BabyRepository babyRepository,
            PlatformTransactionManager transactionManager
    ) {
        this.handoverBriefingRepository = handoverBriefingRepository;
        this.dailyCareRecordProvider = dailyCareRecordProvider;
        this.handoverBriefingGenerator = handoverBriefingGenerator;
        this.babyAccessRepository = babyAccessRepository;
        this.babyRepository = babyRepository;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Transactional(propagation = Propagation.NEVER)
    public HandoverBriefingResponse createBriefing(
            Long userId,
            Long babyId
    ) {
        requireWriteAccess(userId, babyId);
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        DailyReportFacts facts = dailyCareRecordProvider.findToday(babyId, today);

        if (!HandoverBriefingSummary.hasCardRecords(facts)) {
            throw new NoDailyCareRecordException();
        }

        String finalLine;
        try {
            finalLine = handoverBriefingGenerator.generate(facts);
        } catch (HandoverBriefingGenerationException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("handover_ai operation=briefing stage=generation reason=unexpected_error exceptionType={}",
                    e.getClass().getSimpleName());
            throw new HandoverBriefingGenerationException(e);
        }
        try {
            HandoverBriefingSummary.validateNarrative(finalLine, facts);
        } catch (HandoverBriefingGenerationException e) {
            log.warn("handover_ai operation=briefing stage=validation reason=invalid_narrative");
            finalLine = "한 줄 정리: 오늘의 돌봄 기록은 위 항목에서 확인할 수 있습니다.";
        }
        String summary = HandoverBriefingSummary.cardLines(facts) + "\n" + finalLine;
        if (summary.length() > 8000) {
            log.warn("handover_ai operation=briefing stage=validation reason=summary_length_limit");
            throw new HandoverBriefingGenerationException();
        }
        return transactions.execute(status -> {
            babyRepository.findByIdForUpdate(babyId)
                    .orElseThrow(() -> new AccessDeniedException("브리핑 생성 권한이 없습니다."));
            requireWriteAccess(userId, babyId);
            LocalDateTime generatedAt = LocalDateTime.now(SEOUL_ZONE).withNano(0);
            HandoverBriefing briefing = handoverBriefingRepository.save(new HandoverBriefing(
                    today.atStartOfDay(), generatedAt, "COMPLETED", babyId, today, summary, generatedAt));
            return toResponse(briefing);
        });
    }

    @Transactional(readOnly = true)
    public HandoverBriefingResponse getLatestBriefing(Long userId, Long babyId) {
        requireReadAccess(userId, babyId);
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        var latest = handoverBriefingRepository.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId);
        if (latest.isPresent() && today.equals(latest.get().getBriefingDate())) {
            return toResponse(latest.get());
        }

        // 인수인계만 볼 수 있는 보호자에게는 원본 기록을 조회하지 않는다.
        if (canReadHandoverAndCare(userId, babyId)) {
            DailyReportFacts facts = dailyCareRecordProvider.findToday(babyId, today);
            if (HandoverBriefingSummary.hasCardRecords(facts)) {
                return new HandoverBriefingResponse(today,
                        "오늘 기록 미리보기 · 아직 전달된 브리핑이 없습니다.\n" + HandoverBriefingSummary.cardLines(facts));
            }
        }

        HandoverBriefing saved = latest.orElseThrow(HandoverBriefingNotFoundException::new);
        return new HandoverBriefingResponse(saved.getBriefingDate(),
                HandoverBriefingSummary.previousDelivery(saved.getBriefingDate(), saved.getSummary()));
    }

    @Transactional(propagation = Propagation.NEVER)
    public HandoverQuestionResponse answerQuestion(Long userId, Long babyId, String question) {
        requireQuestionAccess(userId, babyId);
        List<Focus> topics = HandoverQuestionFocus.topicsFrom(question)
                .orElseThrow(() -> new BusinessException(ErrorCode.HANDOVER_QUESTION_UNSUPPORTED));
        LocalDate recordDate = LocalDate.now(SEOUL_ZONE);
        if (topics.stream().allMatch(Focus::isCareDetail)) {
            var details = dailyCareRecordProvider.findDetails(babyId, recordDate, topics);
            if (details.isEmpty() && !dailyCareRecordProvider.findToday(babyId, recordDate).hasRecords()) {
                throw new NoDailyCareRecordException();
            }
            String detailAnswer = HandoverCareDetailAnswer.format(topics, details, recordDate);
            requireQuestionAccess(userId, babyId);
            return new HandoverQuestionResponse(recordDate, detailAnswer);
        }
        boolean overview = topics.contains(Focus.OVERVIEW);
        List<Focus> metrics = topics.stream().filter(topic -> topic != Focus.OVERVIEW).toList();
        HandoverQuestionRecords records = metrics.contains(Focus.FEEDING_DETAILS)
                ? dailyCareRecordProvider.findTodayWithFeedings(babyId, recordDate)
                : new HandoverQuestionRecords(dailyCareRecordProvider.findToday(babyId, recordDate), List.of());
        DailyReportFacts facts = records.facts();
        boolean hasCards = HandoverBriefingSummary.hasCardRecords(facts);
        if (!facts.hasRecords() || (overview && !hasCards && !topics.contains(Focus.DIAPERS))) {
            throw new NoDailyCareRecordException();
        }
        String answer = HandoverRecordAnswer.format(metrics, records);
        if (overview && hasCards) {
            String summary = answerOverview(facts);
            answer = answer.isEmpty() ? summary : summary + "\n" + answer;
        }
        // 통계 조회나 요약 생성 중에 보호자 권한이 철회될 수 있다.
        requireQuestionAccess(userId, babyId);
        return new HandoverQuestionResponse(recordDate, answer);
    }

    private String answerOverview(DailyReportFacts facts) {
        try {
            String text = handoverBriefingGenerator.answer(facts, HandoverQuestionFocus.describe(List.of(Focus.OVERVIEW)));
            HandoverBriefingSummary.validateNarrative(text, facts);
            return HandoverBriefingSummary.cardLines(facts) + "\n" + text;
        } catch (HandoverBriefingGenerationException exception) {
            throw new BusinessException(ErrorCode.HANDOVER_QUESTION_UNAVAILABLE);
        }
    }

    private void requireQuestionAccess(Long userId, Long babyId) {
        if (!canReadHandoverAndCare(userId, babyId)) {
            throw new AccessDeniedException("인수인계 및 육아 기록 조회 권한이 필요합니다.");
        }
    }

    private boolean canReadHandoverAndCare(Long userId, Long babyId) {
        return babyAccessRepository.findMemberId(userId, babyId, BabyFeature.HANDOVER.readPermission(), false,
                BabyFeature.CARE.readPermission()).isPresent();
    }

    private void requireWriteAccess(Long userId, Long babyId) {
        if (babyAccessRepository.findMemberId(userId, babyId, BabyFeature.HANDOVER.writePermission(), true,
                BabyFeature.CARE.readPermission()).isEmpty()) {
            throw new AccessDeniedException("브리핑 생성 권한이 없습니다.");
        }
    }

    private void requireReadAccess(Long userId, Long babyId) {
        if (babyAccessRepository.findMemberId(userId, babyId, BabyFeature.HANDOVER.readPermission(), false).isEmpty()) {
            throw new AccessDeniedException("브리핑 조회 권한이 없습니다.");
        }
    }

    private HandoverBriefingResponse toResponse(HandoverBriefing briefing) {
        return new HandoverBriefingResponse(
                briefing.getBriefingDate(),
                HandoverBriefingSummary.forDisplay(briefing.getSummary())
        );
    }
}
