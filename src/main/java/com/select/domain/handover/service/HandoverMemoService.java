package com.select.domain.handover.service;

import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.handover.dto.request.HandoverMemoCreateRequest;
import com.select.domain.handover.dto.response.HandoverMemoResponse;
import com.select.domain.handover.entity.HandoverMemo;
import com.select.domain.handover.exception.HandoverMemoException;
import com.select.domain.handover.repository.HandoverBriefingRepository;
import com.select.domain.handover.repository.HandoverMemoRepository;
import com.select.global.exception.ErrorCode;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
public class HandoverMemoService {

    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    private final HandoverMemoRepository memos;
    private final HandoverBriefingRepository briefings;
    private final BabyAccessRepository access;
    private final BabyRepository babies;
    private final UserRepository users;
    private final HandoverMemoRateLimiter rateLimiter;
    private final TransactionTemplate transactions;

    public HandoverMemoService(HandoverMemoRepository memos, BabyAccessRepository access,
                               BabyRepository babies, UserRepository users, HandoverMemoRateLimiter rateLimiter,
                               HandoverBriefingRepository briefings, PlatformTransactionManager transactionManager) {
        this.memos = memos;
        this.briefings = briefings;
        this.access = access;
        this.babies = babies;
        this.users = users;
        this.rateLimiter = rateLimiter;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Transactional(propagation = Propagation.NEVER)
    public HandoverMemoResponse createMemo(Long babyId, Long userId, HandoverMemoCreateRequest request) {
        requireAuthor(userId, babyId);
        rateLimiter.check(userId, babyId);
        return transactions.execute(status -> {
            users.findByIdForUpdate(userId).filter(User::isActive)
                    .orElseThrow(() -> new AccessDeniedException("활성 사용자가 아닙니다."));
            babies.findByIdForUpdate(babyId)
                    .orElseThrow(() -> new AccessDeniedException("메모 작성 권한이 없습니다."));
            Long authorMemberId = requireAuthor(userId, babyId);
            HandoverMemo memo = memos.save(new HandoverMemo(
                    babyId, authorMemberId, request.content(), LocalDateTime.now(SEOUL_ZONE).withNano(0)));
            return toResponse(memo);
        });
    }

    @Transactional(readOnly = true)
    public HandoverMemoResponse getLatestMemo(Long babyId, Long userId) {
        requireReader(userId, babyId);
        HandoverMemo memo = memos.findTopByBabyIdOrderByCreatedAtDescIdDesc(babyId)
                .orElseThrow(() -> new HandoverMemoException(ErrorCode.HANDOVER_MEMO_NOT_FOUND));
        // 현재 인계 화면은 브리핑을 먼저 저장하고 메모를 나중에 전송한다.
        // 두 테이블의 DATETIME 정밀도가 초 단위이므로 같은 초의 메모는 유지한다.
        var latest = briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId);
        if (latest.isPresent() && memo.getCreatedAt().isBefore(latest.get().getGeneratedAt())) {
            throw new HandoverMemoException(ErrorCode.HANDOVER_MEMO_NOT_FOUND);
        }
        return toResponse(memo);
    }

    private Long requireAuthor(Long userId, Long babyId) {
        return access.findMemberId(userId, babyId, BabyFeature.HANDOVER.writePermission(), true)
                .orElseThrow(() -> new AccessDeniedException("메모 작성 권한이 없습니다."));
    }

    private void requireReader(Long userId, Long babyId) {
        access.findMemberId(userId, babyId, BabyFeature.HANDOVER.readPermission(), false)
                .orElseThrow(() -> new AccessDeniedException("메모 조회 권한이 없습니다."));
    }

    private HandoverMemoResponse toResponse(HandoverMemo memo) {
        return new HandoverMemoResponse(memo.getId(), memo.getContent(), memo.getCreatedAt());
    }
}
