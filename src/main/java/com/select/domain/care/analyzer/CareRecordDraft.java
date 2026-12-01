package com.select.domain.care.analyzer;

import com.select.domain.care.entity.DiaperType;
import com.select.domain.care.entity.FeedingType;
import com.select.domain.care.entity.CareRecordType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CareRecordDraft(
        CareRecordType recordType,
        LocalDateTime occurredAt,
        Integer amountMl,
        Integer durationMinutes,
        FeedingType feedingType,
        DiaperType diaperType,
        String memo,
        BigDecimal temperatureCelsius,
        String cryType
) {
    public CareRecordDraft(
            CareRecordType recordType,
            LocalDateTime occurredAt,
            Integer amountMl,
            Integer durationMinutes,
            FeedingType feedingType,
            DiaperType diaperType,
            String memo
    ) {
        this(recordType, occurredAt, amountMl, durationMinutes, feedingType, diaperType, memo, null, null);
    }
}
