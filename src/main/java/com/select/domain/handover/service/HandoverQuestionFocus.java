package com.select.domain.handover.service;

import com.select.domain.care.entity.FeedingType;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 질문의 모든 항목을 서버가 지원하는 주제로 분류한다. */
public final class HandoverQuestionFocus {

    private static final Pattern CONTEXT = Pattern.compile("(?:^|(?<= )|(?<=[은는이가을를]))"
            + "(?:혹시|오늘(?:은|의)?|(?:우리 *)?(?:아기|아이)(?:는|가|의)?)++");
    private static final Pattern REQUEST = Pattern.compile("(?:좀)?(?:알려|보여|말해|정리해|요약해)"
            + "(?:주세요|주실래요|줘요?|줄래요?|줄수있(?:을까|어|나)요?)$");
    private static final Pattern ENDING = Pattern.compile("(?:어떻게(?:되나요|되는지|됐나요|됐어|돼요?)"
            + "|(?:이었|였)(?:나요|어요|어|는지)|인가요|인지|이에요|예요|이야|어땠(?:나요|어요|어)|어때요?"
            + "|궁금(?:해요?|합니다)|되나요|돼요?|됐어(?:요)?|는지|을까요?|더라|나요|어요|지요?|죠|니|어|야|요)$");
    private static final Pattern PARTICLE = Pattern.compile("(?:은|는|을|를|이|가)$");
    private static final Pattern JOIN = Pattern.compile("그리고|이랑|[과와랑,·/]|하고"
            + "|(?<=먹|먹었|먹였|잤|울었|했)고");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern PUNCTUATION = Pattern.compile("[?!.~]+$");

    private static final String FEED = "(?:(?:전체)?수유|우유|젖|밥)(?:은|는|을|를|의|가|이)?";
    private static final String MILK_SUFFIX = "(?:수유)?(?:만)?(?:은|는|을|를|의|가|이)?";
    private static final String FORMULA_FEED = "분유" + MILK_SUFFIX;
    private static final String BREAST_FEED = "모유" + MILK_SUFFIX;
    private static final String SLEEP = "(?:수면|잠)(?:은|는|을|를|의|가|이)?";
    private static final String TEMP = "(?:체온|온도)(?:은|는|의|가|이|을|를)?";
    private static final String COUNT = "(?:총)?(?:횟수|몇번|몇회)(?:이나)?";
    private static final String AMOUNT = "(?:총)?(?:얼마나|얼마|몇ml|몇밀리리터|몇cc)(?:나|정도)?";
    private static final String DURATION = "(?:총)?(?:시간|몇시간(?:이나)?|몇분(?:이나)?|얼마나)";
    private static final String EAT = "(?:먹었|먹였|먹)";

    enum Focus {
        OVERVIEW("오늘 기록의 항목별 요약", "(?:전체|하루|육아|돌봄|인수인계|오늘)?(?:기록|요약|브리핑)|하루"),
        FEEDING_COUNT("수유 기록 횟수", feedingCount(FEED) + "|" + COUNT + EAT),
        FEEDING_MEASURED("수유량을 측정한 건수", measuredFeedings("수유")),
        FEEDING_TOTAL("측정한 전체 수유량 합계와 측정 건수", feedingAmount(FEED) + "|" + AMOUNT + EAT),
        FEEDING("전체 수유 횟수 및 측정한 수유량 합계", FEED + "(?:기록)?"),
        FORMULA_COUNT("분유 기록 횟수", feedingCount(FORMULA_FEED), FeedingType.FORMULA),
        FORMULA_MEASURED("분유량을 측정한 건수", measuredFeedings(FORMULA_FEED), FeedingType.FORMULA),
        FORMULA("측정한 분유량 합계와 측정 건수", feedingAmount(FORMULA_FEED) + "|" + FORMULA_FEED + "(?:기록)?",
                FeedingType.FORMULA),
        BREAST_MILK_COUNT("모유 기록 횟수", feedingCount(BREAST_FEED), FeedingType.BREAST_MILK),
        BREAST_MILK_MEASURED("모유량을 측정한 건수", measuredFeedings(BREAST_FEED), FeedingType.BREAST_MILK),
        BREAST_MILK("측정한 모유량 합계와 측정 건수", feedingAmount(BREAST_FEED) + "|" + BREAST_FEED + "(?:기록)?",
                FeedingType.BREAST_MILK),
        SLEEP_COUNT("완료된 수면 횟수와 진행 중인 수면 횟수", metricQuestion(SLEEP, COUNT, "잤") + "|" + COUNT + "잤"),
        SLEEP_ONGOING("진행 중인 수면 기록 유무", "(?:지금|현재|아직도?)?(?:" + SLEEP + ")?(?:자는중|자고있|진행중|수면중)"),
        SLEEP_DURATION("완료된 수면 시간 합계", metricQuestion(SLEEP, DURATION, "잤")
                + "|" + SLEEP + "시간(?:은|이)?얼마나|" + DURATION + "잤"),
        SLEEPING("전체 수면 기록 횟수와 완료된 수면 시간 합계", SLEEP + "(?:기록)?"),
        TEMP_AVERAGE("기록된 체온의 평균", "(?:평균" + TEMP + "|" + TEMP + "평균)(?:은|이)?(?:몇도|얼마)?"),
        TEMP_MAX("기록된 체온의 최댓값", "(?:(?:최고|최대|가장높은)" + TEMP + "|" + TEMP + "(?:최고|최대|최댓값))(?:은|이)?(?:몇도|얼마)?"),
        TEMP_MIN("기록된 체온의 최솟값", "(?:(?:최저|최소|가장낮은)" + TEMP + "|" + TEMP + "(?:최저|최소|최솟값))(?:은|이)?(?:몇도|얼마)?"),
        TEMP_COUNT("체온 측정 횟수", metricQuestion(TEMP, COUNT, "(?:쟀|측정했|기록했)")
                + "|" + TEMP + "(?:측정|기록)(?:은|을)?" + COUNT + "(?:했)?"),
        TEMPERATURE("체온 측정 횟수와 평균·최저·최고 체온", TEMP + "(?:기록|몇도)?"),
        DIAPERS("기저귀 교체 기록 횟수", metricQuestion("기저귀(?:는|를|교체)?", COUNT, "(?:갈았|갈아줬|교체했|바꿨)")
                + "|기저귀(?:교체|기록)?"),
        CRYING("울음 기록 횟수", metricQuestion("울음(?:은|이)?", COUNT, "있었")
                + "|울음(?:기록)?|" + COUNT + "울었");

        private final String label;
        private final Pattern wording;
        private final FeedingType feedingType;

        Focus(String label, String wording) {
            this(label, wording, null);
        }

        Focus(String label, String wording, FeedingType feedingType) {
            this.label = label;
            this.wording = Pattern.compile(wording);
            this.feedingType = feedingType;
        }

        FeedingType feedingType() {
            return feedingType;
        }
    }

    private HandoverQuestionFocus() {
    }

    // “수유를 몇 번 했어?”와 “몇 번 수유했어?”는 같은 집계값을 묻는다.
    private static String metricQuestion(String topic, String metric, String verb) {
        return "(?:총)?(?:" + topic + metric + "|" + metric + topic + ")(?:" + verb + ")?";
    }

    private static String feedingCount(String topic) {
        return metricQuestion(topic, COUNT, "(?:했|" + EAT + ")");
    }

    private static String measuredFeedings(String topic) {
        return topic + "[량양]을?(?:기록|측정)한(?:건수|횟수)|(?:측정한|측정된)" + topic + "(?:횟수|건수)";
    }

    private static String feedingAmount(String topic) {
        return "(?:총)?(?:먹은|먹인)?" + topic + "(?:총)?(?:량|양)(?:은|이)?(?:" + AMOUNT + ")?"
                + "|" + metricQuestion(topic, AMOUNT, EAT);
    }

    public static Optional<String> from(String question) {
        return topicsFrom(question).map(HandoverQuestionFocus::describe);
    }

    static String describe(List<Focus> topics) {
        return topics.stream().map(focus -> focus.label).collect(Collectors.joining(", "));
    }

    static Optional<List<Focus>> topicsFrom(String question) {
        if (question == null || question.length() > 300 || question.isBlank()) {
            return Optional.empty();
        }
        String text = Normalizer.normalize(question, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        text = SPACES.matcher(text).replaceAll(" ");
        Set<Focus> topics = new LinkedHashSet<>();
        for (String clause : JOIN.split(text, -1)) {
            String subject = PUNCTUATION.matcher(clause.strip()).replaceFirst("");
            subject = CONTEXT.matcher(subject).replaceAll("").replace(" ", "");
            subject = REQUEST.matcher(subject).replaceFirst("");
            subject = ENDING.matcher(subject).replaceFirst("");
            subject = PARTICLE.matcher(subject).replaceFirst("");
            // '오늘 하루'에 한해 당일로 해석하고, '최근 하루'처럼 범위가 다른 표현은 유지한다.
            if (clause.contains("오늘") && subject.startsWith("하루") && subject.length() > 2) {
                subject = subject.replaceFirst("^하루(?:동안)?", "");
            }
            Optional<Focus> focus = match(subject);
            if (focus.isEmpty()) {
                return Optional.empty();
            }
            topics.add(focus.get());
        }
        return Optional.of(List.copyOf(topics));
    }

    private static Optional<Focus> match(String subject) {
        for (Focus focus : Focus.values()) {
            if (focus.wording.matcher(subject).matches()) {
                return Optional.of(focus);
            }
        }
        return Optional.empty();
    }
}
