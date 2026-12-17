package com.select.domain.growth.service;

import com.select.domain.baby.entity.Baby;
import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.repository.BabyAccessRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.growth.dto.request.GrowthRecordCreateRequest;
import com.select.domain.growth.dto.response.GrowthRecordCreateResponse;
import com.select.domain.growth.dto.response.GrowthRecordItem;
import com.select.domain.growth.dto.response.GrowthComparisonResponse;
import com.select.domain.growth.dto.response.GrowthRecordPage;
import org.springframework.data.domain.PageRequest;
import com.select.domain.growth.entity.GrowthRecord;
import com.select.domain.growth.repository.GrowthRepository;
import com.select.domain.growth.standard.GrowthStandardService;
import com.select.global.exception.BusinessException;
import com.select.global.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;

@Service
@Transactional(readOnly = true)
public class GrowthServiceImpl implements GrowthService{

    private final GrowthRepository growthRepository;
    private final BabyAccessRepository babyAccess;
    private final BabyRepository babyRepository;
    private final GrowthStandardService growthStandardService;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public GrowthServiceImpl(GrowthRepository growthRepository, BabyAccessRepository babyAccess,
                             BabyRepository babyRepository, GrowthStandardService growthStandardService,
                             PlatformTransactionManager transactionManager, Clock clock) {
        this.growthRepository = growthRepository;
        this.babyAccess = babyAccess;
        this.babyRepository = babyRepository;
        this.growthStandardService = growthStandardService;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public GrowthRecordPage listGrowth(Long babyId, Long userId,
            LocalDate from, LocalDate to, Long cursor, int limit) {
        requireAccess(babyId, userId, false);
        if ((from != null && to != null && from.isAfter(to)) || limit < 1 || limit > 100 || (cursor != null && cursor < 1)) {
            throw new BusinessException(ErrorCode.REQUEST_ERROR);
        }
        var results = growthRepository.findPage(babyId, from, to, cursor, PageRequest.of(0, limit + 1));
        boolean more = results.size() > limit;
        var items = results.stream().limit(limit).map(GrowthRecordItem::from).toList();
        Long next = more ? items.get(items.size() - 1).growthRecordId() : null;
        return new GrowthRecordPage(items, next);
    }

    @Override
    public GrowthComparisonResponse compareGrowth(Long babyId, Long userId, Long growthRecordId) {
        requireAccess(babyId, userId, false);
        GrowthRecord current = growthRepository.findByIdAndBaby_Id(growthRecordId, babyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.GROWTH_RECORD_NOT_FOUND));
        var standard = growthStandardService.assess(current.getBaby(), current);
        var previous = growthRepository.findFirstByBaby_IdAndMeasuredDateLessThanOrderByMeasuredDateDescIdDesc(babyId, current.getMeasuredDate());
        if (previous.isEmpty()) return new GrowthComparisonResponse(GrowthRecordItem.from(current), null, null, standard);
        GrowthRecord old = previous.get();
        var change = new GrowthComparisonResponse.Change(
                java.time.temporal.ChronoUnit.DAYS.between(old.getMeasuredDate(), current.getMeasuredDate()),
                difference(current.getHeight(), old.getHeight()), difference(current.getWeight(), old.getWeight()));
        return new GrowthComparisonResponse(GrowthRecordItem.from(current), GrowthRecordItem.from(old), change, standard);
    }

    private java.math.BigDecimal difference(java.math.BigDecimal current, java.math.BigDecimal previous) {
        return current == null || previous == null ? null : current.subtract(previous);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public GrowthRecordCreateResponse createGrowth(
            Long babyId,
            Long userId,
            GrowthRecordCreateRequest request
    ) {
        requireAccess(babyId, userId, true);
        return transactions.execute(status -> createWithLock(babyId, userId, request));
    }

    private GrowthRecordCreateResponse createWithLock(Long babyId, Long userId, GrowthRecordCreateRequest request) {
        Baby baby = babyRepository.findByIdForUpdate(babyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.BABY_MEMBER_NOT_FOUND));
        Long memberId = requireAccess(babyId, userId, true);
        // 2. 키와 몸무게 둘중에 하나라도 입력했는지 확인
        if (request.heightCm() == null &&
                request.weightKg() == null) {
            throw new BusinessException(
                    ErrorCode.GROWTH_VALUE_REQUIRED
            );
        }
        if (request.measuredDate().isAfter(LocalDate.now(clock))) {
            throw new BusinessException(
                    ErrorCode.GROWTH_INVALID_DATE
            );
        }
        // READ_COMMITTED keeps this check and the membership recheck current after waiting for the baby lock.
        if (growthRepository.existsByBaby_IdAndMeasuredDate(babyId, request.measuredDate())) {
            throw new BusinessException(ErrorCode.GROWTH_DUPLICATE_DATE);
        }

        // 5. 성장 기록 생성
        GrowthRecord growthRecord = new GrowthRecord(
                baby,
                memberId,
                request.heightCm(),
                request.weightKg(),
                request.measuredDate(),
                request.memo()
        );

        // 6. DB 저장
        GrowthRecord saved = growthRepository.save(growthRecord);

        // 7. Response 반환
        return new GrowthRecordCreateResponse(
              saved.getId(),
                babyId,
                saved.getHeight(),
                saved.getWeight(),
                saved.getMeasuredDate(),
                saved.getMemo(),
                saved.getCreatedAt(),
                saved.getAuthorMemberId()
        );
    }

    private Long requireAccess(Long babyId, Long userId, boolean writing) {
        String permission = writing ? BabyFeature.GROWTH.writePermission() : BabyFeature.GROWTH.readPermission();
        return babyAccess.findMemberId(userId, babyId, permission, writing)
                .orElseThrow(() -> new BusinessException(babyAccess.isActiveMember(userId, babyId)
                        ? ErrorCode.ACCESS_DENIED : ErrorCode.BABY_MEMBER_NOT_FOUND));
    }
}
