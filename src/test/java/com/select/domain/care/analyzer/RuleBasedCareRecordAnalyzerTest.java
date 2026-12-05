package com.select.domain.care.analyzer;

import com.select.domain.care.entity.DiaperType;
import com.select.domain.care.entity.FeedingType;
import com.select.domain.care.entity.CareRecordType;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RuleBasedCareRecordAnalyzerTest {

    private final RuleBasedCareRecordAnalyzer analyzer = new RuleBasedCareRecordAnalyzer();
    private final LocalDateTime referenceTime = LocalDateTime.of(2026, 11, 3, 20, 30);

    @Test
    void analyzesFormulaFeedingWithAmountAndTime() {
        List<CareRecordDraft> records = analyzer.analyze("오후 2시에 분유 100ml 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.FEEDING);
        assertThat(record.feedingType()).isEqualTo(FeedingType.FORMULA);
        assertThat(record.amountMl()).isEqualTo(100);
        assertThat(record.occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 14, 0));
        assertThat(record.memo()).isEqualTo("오후 2시에 분유 100ml 먹였어");
    }

    @Test
    void analyzesBreastMilkFeedingWithKoreanHour() {
        List<CareRecordDraft> records = analyzer.analyze("두 시에 모유 수유했어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.FEEDING);
        assertThat(record.feedingType()).isEqualTo(FeedingType.BREAST_MILK);
        assertThat(record.occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 14, 0));
    }

    @Test
    void analyzesBabyFoodFeedingYesterday() {
        List<CareRecordDraft> records = analyzer.analyze("어제 저녁 7시에 이유식 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.FEEDING);
        assertThat(record.feedingType()).isEqualTo(FeedingType.BABY_FOOD);
        assertThat(record.occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 2, 19, 0));
    }

    @Test
    void matchesStandaloneBabyFoodWordsWithoutMatchingSubstrings() {
        List<CareRecordDraft> feeding = analyzer.analyze("죽을 먹였어", referenceTime);

        assertThat(feeding).hasSize(1);
        assertThat(feeding.getFirst().feedingType()).isEqualTo(FeedingType.BABY_FOOD);
        assertThat(analyzer.analyze("아기가 죽었어", referenceTime)).isEmpty();
        assertThat(analyzer.analyze("밥상 차렸어", referenceTime)).isEmpty();
    }

    @Test
    void analyzesFeedingFromAmountWithoutFeedingKeyword() {
        List<CareRecordDraft> records = analyzer.analyze("100ml 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.FEEDING);
        assertThat(record.feedingType()).isEqualTo(FeedingType.OTHER);
        assertThat(record.amountMl()).isEqualTo(100);
        assertThat(record.occurredAt()).isEqualTo(referenceTime);
    }

    @Test
    void analyzesSleepDurationWithHoursAndMinutes() {
        List<CareRecordDraft> records = analyzer.analyze("어제 밤 11시부터 2시간 30분 잤어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.SLEEP);
        assertThat(record.durationMinutes()).isEqualTo(150);
        assertThat(record.occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 2, 23, 0));
    }

    @Test
    void durationHoursAreNotParsedAsClockTime() {
        List<CareRecordDraft> records = analyzer.analyze("2시간 잤어요", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.get(0).recordType()).isEqualTo(CareRecordType.SLEEP);
        assertThat(records.get(0).durationMinutes()).isEqualTo(120);
        assertThat(records.get(0).occurredAt()).isEqualTo(referenceTime);
    }

    @Test
    void analyzesSleepDurationInMinutes() {
        List<CareRecordDraft> records = analyzer.analyze("30분 잠들었어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.SLEEP);
        assertThat(record.durationMinutes()).isEqualTo(30);
        assertThat(record.occurredAt()).isEqualTo(referenceTime);
    }

    @Test
    void analyzesStoolDiaper() {
        List<CareRecordDraft> records = analyzer.analyze("기저귀에 응가 했어", referenceTime);

        assertThat(records).hasSize(1);
        CareRecordDraft record = records.get(0);
        assertThat(record.recordType()).isEqualTo(CareRecordType.DIAPER);
        assertThat(record.diaperType()).isEqualTo(DiaperType.STOOL);
        assertThat(record.occurredAt()).isEqualTo(referenceTime);
    }

    @Test
    void analyzesMixedDiaper() {
        List<CareRecordDraft> records = analyzer.analyze("오줌이랑 응가 했어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.get(0).diaperType()).isEqualTo(DiaperType.MIXED);
    }

    @Test
    void analyzesDiaperWithoutDetailAsOther() {
        List<CareRecordDraft> records = analyzer.analyze("기저귀 갈았어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.get(0).recordType()).isEqualTo(CareRecordType.DIAPER);
        assertThat(records.get(0).diaperType()).isEqualTo(DiaperType.OTHER);
    }

    @Test
    void analyzesMultipleRecordsFromOneTranscript() {
        List<CareRecordDraft> records = analyzer.analyze("분유 120ml 먹이고 기저귀 갈았어", referenceTime);

        assertThat(records).extracting(CareRecordDraft::recordType)
                .containsExactly(CareRecordType.FEEDING, CareRecordType.DIAPER);
        assertThat(records.get(0).amountMl()).isEqualTo(120);
    }

    @Test
    void doesNotSplitDiaperMemo() {
        String transcript = "분유 120ml 먹이고 기저귀 갈았어";

        List<CareRecordDraft> records = analyzer.analyze(transcript, referenceTime);

        assertThat(records).extracting(CareRecordDraft::recordType)
                .containsExactly(CareRecordType.FEEDING, CareRecordType.DIAPER);
        assertThat(records.get(0).memo()).isEqualTo("분유 120ml 먹이고");
        assertThat(records.get(1).memo()).isEqualTo(transcript);
    }

    @Test
    void classifiesFeedingSleepTemperatureAndCryFromOneTranscript() {
        String transcript = "오후 2시에 분유 120ml 먹이고 2시간 낮잠 잤고 체온 36.5도, 배고파서 아기가 3번 울었어요";
        List<CareRecordDraft> records = analyzer.analyze(
                transcript,
                referenceTime
        );

        assertThat(records).extracting(CareRecordDraft::recordType)
                .containsExactly(
                        CareRecordType.FEEDING, CareRecordType.SLEEP,
                        CareRecordType.TEMPERATURE, CareRecordType.CRY
                );
        assertThat(records.get(0).amountMl()).isEqualTo(120);
        assertThat(records.get(1).durationMinutes()).isEqualTo(120);
        assertThat(records.get(2).temperatureCelsius()).isEqualByComparingTo(new BigDecimal("36.5"));
        assertThat(records.get(3).cryType()).isEqualTo("HUNGER");
        assertThat(records).extracting(CareRecordDraft::memo).containsExactly(
                "오후 2시에 분유 120ml 먹이고",
                "2시간 낮잠 잤고",
                "체온 36.5도",
                "배고파서 아기가 3번 울었어요"
        );
    }

    @Test
    void storesOnlyMatchingSentenceInEachCategoryMemo() {
        String transcript = "오전 8시에 분유 120ml 먹였어요. 2시간 낮잠을 잤어요. "
                + "오후 2시에 아기 체온을 쟀는데 36.5도였어요. "
                + "배고파서 3번 울었고 16분 동안 달랬어요.";

        List<CareRecordDraft> records = analyzer.analyze(transcript, referenceTime);

        assertThat(records).extracting(CareRecordDraft::recordType)
                .containsExactly(
                        CareRecordType.FEEDING,
                        CareRecordType.SLEEP,
                        CareRecordType.TEMPERATURE,
                        CareRecordType.CRY
                );
        assertThat(records).extracting(CareRecordDraft::memo).containsExactly(
                "오전 8시에 분유 120ml 먹였어요",
                "2시간 낮잠을 잤어요",
                "오후 2시에 아기 체온을 쟀는데 36.5도였어요",
                "배고파서 3번 울었고 16분 동안 달랬어요"
        );
    }

    @Test
    void includesSleepDurationInSleepMemoWithoutLeakingIntoFeedingMemo() {
        String transcript = "오전 8시에 분유 120ml 먹였어요. 30분 동안 낮잠 잤어요. "
                + "오후 2시에 체온 36.5도였어요. 배고파서 3번 울었고 16분 동안 달랬어요.";

        List<CareRecordDraft> records = analyzer.analyze(transcript, referenceTime);

        assertThat(records).extracting(CareRecordDraft::recordType)
                .containsExactly(
                        CareRecordType.FEEDING,
                        CareRecordType.SLEEP,
                        CareRecordType.TEMPERATURE,
                        CareRecordType.CRY
                );
        assertThat(records).extracting(CareRecordDraft::memo).containsExactly(
                "오전 8시에 분유 120ml 먹였어요",
                "30분 동안 낮잠 잤어요",
                "오후 2시에 체온 36.5도였어요",
                "배고파서 3번 울었고 16분 동안 달랬어요"
        );
    }

    @Test
    void includesApproximateSleepDurationInMemo() {
        List<CareRecordDraft> records = analyzer.analyze("30분 정도 잤어요", referenceTime);

        assertThat(records).singleElement()
                .satisfies(record -> {
                    assertThat(record.recordType()).isEqualTo(CareRecordType.SLEEP);
                    assertThat(record.memo()).isEqualTo("30분 정도 잤어요");
                });
    }

    @Test
    void startsCryMemoAtPositiveCryAfterEarlierNegatedCry() {
        List<CareRecordDraft> records = analyzer.analyze(
                "안 울었고 분유 먹였는데 나중에 칭얼거렸어요",
                referenceTime
        );

        assertThat(records).filteredOn(record -> record.recordType() == CareRecordType.CRY)
                .singleElement()
                .extracting(CareRecordDraft::memo)
                .isEqualTo("칭얼거렸어요");
    }

    @Test
    void doesNotTreatHourDurationAsClockTimeWhenStartingCryMemo() {
        List<CareRecordDraft> records = analyzer.analyze("2시간 지나고 울었어요", referenceTime);

        assertThat(records).singleElement()
                .satisfies(record -> {
                    assertThat(record.recordType()).isEqualTo(CareRecordType.CRY);
                    assertThat(record.memo()).isEqualTo("울었어요");
                });
    }

    @Test
    void preservesFullDraftMemoWhenCategoryCueCannotBeLocated() {
        String transcript = "기록에 남길 내용입니다.";
        CareRecordDraft draft = new CareRecordDraft(
                CareRecordType.DIAPER, referenceTime, null, null, null, null, transcript
        );

        CareRecordDraft result = analyzer.withCategoryMemo(draft, transcript, List.of(draft));

        assertThat(result.memo()).isEqualTo(transcript);
    }

    @Test
    void classifiesTemperatureWrittenWithCelsiusSymbol() {
        List<CareRecordDraft> records = analyzer.analyze("체온은 37.2℃예요", referenceTime);

        assertThat(records).singleElement()
                .satisfies(record -> {
                    assertThat(record.recordType()).isEqualTo(CareRecordType.TEMPERATURE);
                    assertThat(record.temperatureCelsius()).isEqualByComparingTo("37.2");
                });
    }

    @Test
    void rejectsTemperatureOutsideSupportedRange() {
        assertThat(analyzer.analyze("체온이 46도예요", referenceTime)).isEmpty();
    }

    @Test
    void requiresTemperatureContextAndIgnoresOtherDegrees() {
        assertThat(analyzer.analyze("40도", referenceTime)).isEmpty();
        assertThat(analyzer.analyze("열심히 40도 걸었어요", referenceTime)).isEmpty();
        assertThat(analyzer.analyze("분유 물 40도로 타서 120ml 먹였어요", referenceTime))
                .extracting(CareRecordDraft::recordType)
                .containsExactly(CareRecordType.FEEDING);
        List<CareRecordDraft> temperatureAfterWater = analyzer.analyze(
                "분유 물 40도로 타서 먹이고 체온을 재니 36.5도예요", referenceTime
        );
        assertThat(temperatureAfterWater)
                .extracting(CareRecordDraft::recordType)
                .containsExactly(CareRecordType.FEEDING, CareRecordType.TEMPERATURE);
        assertThat(temperatureAfterWater.getLast().temperatureCelsius()).isEqualByComparingTo("36.5");
        assertThat(analyzer.analyze("실내 온도 30도예요", referenceTime)).isEmpty();
    }

    @Test
    void rejectsTemperatureBelowSupportedRange() {
        assertThat(analyzer.analyze("체온 29.9도예요", referenceTime)).isEmpty();
    }

    @Test
    void acceptsTemperatureAtUpperBoundaryAndRejectsAboveIt() {
        List<CareRecordDraft> atBoundary = analyzer.analyze("체온 45.0도예요", referenceTime);

        assertThat(atBoundary).singleElement()
                .satisfies(record -> assertThat(record.temperatureCelsius())
                        .isEqualByComparingTo("45.0"));
        assertThat(analyzer.analyze("체온 45.1도예요", referenceTime)).isEmpty();
    }

    @Test
    void classifiesCryReasonWhenExplicitlyMentioned() {
        List<CareRecordDraft> records = analyzer.analyze("배고파서 울었어요", referenceTime);

        assertThat(records).singleElement()
                .satisfies(record -> {
                    assertThat(record.recordType()).isEqualTo(CareRecordType.CRY);
                    assertThat(record.cryType()).isEqualTo("HUNGER");
                });
    }

    @Test
    void ignoresNegatedCryMentions() {
        assertThat(analyzer.analyze("아기가 안 울었어요", referenceTime)).isEmpty();
        assertThat(analyzer.analyze("아기가 울지 않았어요", referenceTime)).isEmpty();
        assertThat(analyzer.analyze("울음 없이 잘 잤어요", referenceTime))
                .extracting(CareRecordDraft::recordType)
                .containsExactly(CareRecordType.SLEEP);
    }

    @Test
    void parsesColonTime() {
        List<CareRecordDraft> records = analyzer.analyze("14:30에 분유 80ml 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.get(0).occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 14, 30));
    }

    @Test
    void parsesMorningMeridiem() {
        List<CareRecordDraft> records = analyzer.analyze("오전 9시에 분유 90ml 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.get(0).occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 9, 0));
    }

    @Test
    void parsesNightTwelveAsMidnight() {
        List<CareRecordDraft> records = analyzer.analyze("밤 12시에 분유 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.getFirst().occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 0, 0));
    }

    @Test
    void parsesDawnTimeAsEarlyMorning() {
        List<CareRecordDraft> records = analyzer.analyze("새벽 4시에 분유 60ml 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.getFirst().occurredAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 4, 0));
    }

    @Test
    void ignoresAmountWhenNoFeedingContext() {
        List<CareRecordDraft> records = analyzer.analyze("물 100ml 마셨어", referenceTime);

        assertThat(records).isEmpty();
    }

    @Test
    void returnsEmptyForUnrelatedTranscript() {
        List<CareRecordDraft> records = analyzer.analyze("오늘 기분이 좋아", referenceTime);

        assertThat(records).isEmpty();
    }

    @Test
    void returnsEmptyForBlankTranscript() {
        assertThat(analyzer.analyze("   ", referenceTime)).isEmpty();
        assertThat(analyzer.analyze(null, referenceTime)).isEmpty();
    }

    @Test
    void ignoresAmountsOutsideTheSupportedRange() {
        List<CareRecordDraft> records = analyzer.analyze("분유 999999999999999999999999ml 먹였어", referenceTime);

        assertThat(records).hasSize(1);
        assertThat(records.getFirst().amountMl()).isNull();
    }

    @Test
    void ignoresOverflowingOrUnreasonableSleepDurations() {
        List<CareRecordDraft> overflow = analyzer.analyze("999999999999999999999시간 잤어요", referenceTime);
        List<CareRecordDraft> tooLong = analyzer.analyze("25시간 잤어요", referenceTime);

        assertThat(overflow).hasSize(1);
        assertThat(overflow.getFirst().durationMinutes()).isNull();
        assertThat(tooLong).hasSize(1);
        assertThat(tooLong.getFirst().durationMinutes()).isNull();
    }
}
