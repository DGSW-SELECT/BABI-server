package com.select.domain.handover.service;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 질문의 모든 항목을 서버가 지원하는 주제로 분류한다. */
public final class HandoverQuestionFocus {

    private static final Pattern CONTEXT = Pattern.compile("(?:^|(?<= )|(?<=[은는이가을를]))"
            + "(?:혹시|바비야|오늘(?:은|의|자)?|금일|(?:우리 *)?(?:아기|애기|아이|아가|애)(?:는|가|의)?)++");
    private static final Pattern REQUEST = Pattern.compile("(?:좀)?(?:(?:알려|보여|말해|(?:총정리|정리|요약|확인|설명|브리핑)(?:좀)?해)"
            + "(?:주세요|주실래요|주라|줘요?|봐요?|줄래요?|(?:주실|줄)수있(?:을까|어|나)요?)"
            + "|(?:(?:정리|요약)(?:좀)?)?부탁(?:해요?|드립니다|할게요?)|(?:보고|알고)싶(?:어요?|습니다)|(?:볼|알)수있(?:을까|어|나)요?|좀)$");
    private static final String HOW_WAS_TODAY = "(?:어땠(?:나요|어요?|는지)|어때요?|어떤가요)";
    private static final Pattern ENDING = Pattern.compile("(?:어떻게(?:되나요|되는지|됐나요|됐어|돼요?|되죠|되니)"
            + "|(?:이었|였)(?:나요|어요|어|는지)|인가요|인지|이에요|예요|이야|" + HOW_WAS_TODAY
            + "|궁금(?:해요?|합니다)|되나요|돼요?|됐어(?:요)?|는지|을까요?|더라|나요|어요|지요?|죠|니|어|야|요)$");
    private static final Pattern FEEDING_PAIR = Pattern.compile("수유 *(?:횟수 *(?:와|랑|하고|및) *(?:양|량)"
            + "|[량양] *(?:과|이랑|하고|및) *횟수)");
    private static final Pattern PARTICLE = Pattern.compile("[은는을를이가도]$");
    private static final Pattern RECORD_SUFFIX = Pattern.compile("(?:기록|내역|요약)$");
    private static final Pattern REQUEST_JOIN = Pattern.compile("(?:알려|보여|말해) *주고 *,?");
    private static final Pattern JOIN = Pattern.compile("(?:[,?!] *)?(?:그리고|및|또한)|이랑|[과와랑,·ᆞ/+&]|하고(?! *있)"
            + "|[?!]+(?= *[가-힣])"
            + "|(?:이고|(?<=먹|먹었|먹였|잤|울었|했|쟀|마셨|얼마)고|(?<=자)고(?! *있)) *,?");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern PUNCTUATION = Pattern.compile("[?!.~]+$");
    private static final Pattern BARE_CARE_TOPIC = Pattern.compile(
            "(?:체온|온도|수면|잠|울음(?:소리)?)(?:기록|내역)?");

    private static final String ALL = "(?:전체(?:적으로|로|다)?|전부다?|모두다?|다|싹다|전반적으로)";
    private static final Pattern QUALIFIER = Pattern.compile("(?:에대해(?:서)?|한번에|한눈에|한꺼번에|둘다|같이|함께|각각"
            + "|합쳐서|묶어서|간단히|간략히|자세히|"
            + ALL + ")(?:을|를)?$");
    private static final String RECORD = "(?:(?:기록|내역|정보|현황|요약)(?:이?있)?)?";

    private static final String FEED = "(?:수유|분유|우유|젖|밥)(?:은|는|을|를|의|가|이)?";
    private static final String SLEEP = "(?:수면|잠)(?:은|는|을|를|의|가|이)?";
    private static final String TEMP = "(?:체온|온도)(?:은|는|의|가|이|을|를)?";
    // 항목 경계만 후보로 삼아 '수면 시간', '평균 체온' 같은 표현을 한 묶음으로 읽는다.
    private static final Pattern RECORD_START = Pattern.compile("(?:총)?(?:" + FEED + "|" + SLEEP
            + "|(?:평균|최고|최저|최대|최소|가장높은|가장낮은)?" + TEMP + "|먹은양|잔시간|기저귀|울음)");
    private static final String COUNT = "(?:총)?(?:횟수|몇번|몇회)(?:이나)?";
    private static final String AMOUNT = "(?:총)?(?:얼마나|얼만큼|얼마|몇ml|몇미리|몇밀리(?:리터)?|몇cc|몇씨씨)(?:나|정도)?";
    private static final String DURATION = "(?:총)?(?:시간|몇시간|몇분|얼마나|얼만큼)(?:동안|정도)?";
    private static final String EAT = "(?:먹었|먹였|먹|마셨)";
    private static final String FEEDING_RECORDS = "(?:수유(?:한)?(?:기록|내역)(?:들)?|수유[량양])(?:을|를|은|는|도)?";
    private static final String PER_RECORD = "(?:각각|하나씩|하나하나|한(?:건|개|번)씩|한건한건"
            + "|건별로|개별로|회차별로|시간순으로|따로(?:따로)?)";
    private static final Pattern CARE_DETAIL_REQUEST = Pattern.compile(
            "(체온|온도|수면|잠|울음(?:소리)?|기록|내역)들?[을를은는도]?(?:" + PER_RECORD + "|별로)"
                    + "|각각의?(?=체온|온도|수면|잠|울음)");

    enum Focus {
        OVERVIEW("오늘 기록의 항목별 요약", ALL + "|(?:거|꺼|것|기록|내용)" + ALL
                + "|(?:" + ALL + "|전체적인|모든)?(?:하루|육아|돌봄|인수인계)?(?:기록|내역|요약|브리핑|내용)"
                + "|(?:어떤)?하루|있었던일|무슨일이?있었|어떻게보냈|[뭐뭘]했|(?:어떤|무슨)?기록이?있(?:었)?|인수인계"),
        FEEDING_COUNT("수유 기록 횟수", metricQuestion(FEED, COUNT, "(?:했|" + EAT + ")")
                + "|" + COUNT + EAT),
        FEEDING_MEASURED("수유량을 측정한 건수", "수유[량양]을?(?:기록|측정)한(?:건수|횟수)|(?:측정한|측정된)수유(?:횟수|건수)"),
        FEEDING_DETAILS("수유 기록별 시각과 종류, 수유량", FEEDING_RECORDS + PER_RECORD
                + "|" + PER_RECORD + "의?" + FEEDING_RECORDS + "|수유(?:기록|내역)별로"),
        FEEDING_TOTAL("측정한 전체 수유량 합계와 측정 건수",
                "(?:총)?(?:먹은|먹인)?" + FEED + "(?:총)?(?:량|양)(?:은|이)?(?:" + AMOUNT + ")?"
                        + "|" + metricQuestion(FEED, AMOUNT, EAT) + "|" + AMOUNT + EAT
                        + "|(?:총)?(?:먹은|먹인|수유한)(?:양|총량)|수유량합계"),
        FEEDING("전체 수유 횟수 및 측정한 수유량 합계", FEED + RECORD
                + "|수유(?:를|는)?(?:얼마나)?했|(?:먹은|수유한)(?:기록|거)|(?:" + FEED + ")?먹었"),
        SLEEP_COUNT("완료된 수면 횟수와 진행 중인 수면 횟수", metricQuestion(SLEEP, COUNT, "잤") + "|" + COUNT + "잤"),
        SLEEP_ONGOING("진행 중인 수면 기록 유무", "(?:지금|현재)?(?:" + SLEEP + ")?(?:자는중|자고있|진행중|수면중|수면하고있)|(?:지금|현재)자"),
        SLEEP_DURATION("완료된 수면 시간 합계", metricQuestion(SLEEP, DURATION, "(?:잤|했|자)")
                + "|(?:총)?" + SLEEP + "시간(?:은|이)?(?:얼마나|몇시간|몇분)|" + DURATION + "(?:잤|자)"
                + "|(?:총)?(?:잠을?)?잔시간|수면량"),
        SLEEPING("전체 수면 기록 횟수와 완료된 수면 시간 합계", SLEEP + RECORD + "|(?:잠을?)?잤|(?:잔|수면한)(?:기록|거)"),
        TEMP_AVERAGE("기록된 체온의 평균", "(?:평균" + TEMP + "|" + TEMP + "평균)(?:은|이)?(?:몇도|얼마)?"),
        TEMP_MAX("기록된 체온의 최댓값", "(?:(?:최고|최대|가장높은)" + TEMP + "|" + TEMP + "(?:최고|최대|최댓값))(?:은|이)?(?:몇도|얼마)?"),
        TEMP_MIN("기록된 체온의 최솟값", "(?:(?:최저|최소|가장낮은)" + TEMP + "|" + TEMP + "(?:최저|최소|최솟값))(?:은|이)?(?:몇도|얼마)?"),
        TEMP_COUNT("체온 측정 횟수", metricQuestion(TEMP, COUNT, "(?:쟀|측정했|기록했)")
                + "|" + TEMP + "(?:측정|기록)(?:은|을)?" + COUNT + "(?:했)?"),
        TEMPERATURE("체온 측정 횟수와 평균·최저·최고 체온", TEMP + "(?:몇도|얼마|" + RECORD + ")"),
        DIAPERS("기저귀 교체 기록 횟수", metricQuestion("기저귀(?:는|를|교체|교환)?", COUNT, "(?:갈았|갈아줬|교체했|교환했|바꿨)")
                + "|기저귀(?:교체|교환)?" + RECORD + "|기저귀(?:바꾼|갈아준)횟수"),
        CRYING("울음 기록 횟수", metricQuestion("울음(?:은|이)?", COUNT, "있었")
                + "|울음(?:소리)?" + RECORD + "|" + COUNT + "울었|(?:많이)?울었"),
        TEMP_DETAILS("체온 기록별 측정 시각과 체온"),
        SLEEP_DETAILS("수면 기록별 시작·종료 시각과 수면 시간"),
        CRY_DETAILS("울음 기록별 시각과 유형");

        private static final Map<Focus, Focus> DETAIL_TOPICS = Map.of(
                TEMPERATURE, TEMP_DETAILS, SLEEPING, SLEEP_DETAILS, CRYING, CRY_DETAILS);

        private final String label;
        private final Pattern wording;

        Focus(String label) {
            this.label = label;
            this.wording = null;
        }

        Focus(String label, String wording) {
            this.label = label;
            this.wording = Pattern.compile(wording);
        }

        boolean isDetail() {
            return this == FEEDING_DETAILS || DETAIL_TOPICS.containsValue(this);
        }
    }

    private HandoverQuestionFocus() {
    }

    // “수유를 몇 번 했어?”와 “몇 번 수유했어?”는 같은 집계값을 묻는다.
    private static String metricQuestion(String topic, String metric, String verb) {
        return "(?:총)?(?:" + topic + metric + "|" + metric + topic + ")(?:" + verb + ")?";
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
        // '수유 횟수와 양'은 둘을 모두 보여 주는 일반 수유 답변으로 처리한다.
        text = FEEDING_PAIR.matcher(text).replaceAll("수유");
        Set<Focus> topics = new LinkedHashSet<>();
        for (String request : REQUEST_JOIN.split(text, -1)) {
            if (!addRequest(request, topics)) {
                return Optional.empty();
            }
        }
        return Optional.of(List.copyOf(topics));
    }

    private static boolean addRequest(String request, Set<Focus> topics) {
        String[] clauses = JOIN.split(request, -1);
        for (int index = 0; index < clauses.length; index++) {
            String clause = clauses[index];
            // '체온, 수면 기록을 각각'은 한 목록이다. '체온을 보여주고 수면 시간도'는 별개 요청이다.
            int last = index;
            while (last + 1 < clauses.length && BARE_CARE_TOPIC.matcher(careSubject(clauses[last])).matches()) {
                last++;
            }
            if (addCareDetails(clauses, index, last, topics)) {
                index = last;
                continue;
            }
            boolean hasOtherTopic = index > 0 && !topics.contains(Focus.FEEDING_DETAILS);
            String subject = subjectOf(clause, hasOtherTopic);
            Optional<Focus> single = classify(subject);
            if (single.isPresent()) {
                topics.add(single.get());
            } else if (!addRecordList(subject, topics)) {
                return false;
            }
        }
        return true;
    }

    private static String compact(String clause) {
        return CONTEXT.matcher(clause.strip()).replaceAll("").replace(" ", "");
    }

    private static String careSubject(String clause) {
        return withoutDayPrefix(clause, compact(clause))
                .replace("체온측정기록", "체온기록").replace("체온측정내역", "체온내역");
    }

    private static boolean addCareDetails(String[] clauses, int first, int last, Set<Focus> topics) {
        String text = careSubject(clauses[last]);
        Matcher detail = CARE_DETAIL_REQUEST.matcher(text);
        if (!detail.find()) {
            return false;
        }
        // ‘수유와 수면 각각’은 두 요약 요청이다. ‘수면 기록을 각각’은 명시적인 목록 요청이다.
        if (first > 0 && detail.group().endsWith("각각") && !text.contains("기록") && !text.contains("내역")) {
            return false;
        }
        String subject = subjectOf(detail.replaceAll("$1"), false);
        Set<Focus> requested = new LinkedHashSet<>();
        for (int i = first; i < last; i++) {
            if (!addRecord(careSubject(clauses[i]), requested)) {
                return false;
            }
        }
        if (!addRecord(subject, requested) && !addRecordList(subject, requested)) {
            return false;
        }
        if (!requested.stream().allMatch(Focus.DETAIL_TOPICS::containsKey)) {
            return false;
        }
        requested.forEach(topic -> topics.add(Focus.DETAIL_TOPICS.get(topic)));
        return true;
    }

    private static String subjectOf(String clause, boolean hasOtherTopic) {
        String subject = PUNCTUATION.matcher(clause.strip()).replaceFirst("");
        subject = compact(subject);
        Matcher request = REQUEST.matcher(subject);
        if (request.find()) {
            if (request.start() == 0 && (subject.contains("요약") || subject.contains("정리"))) {
                return "요약";
            }
            subject = subject.substring(0, request.start());
        }
        // '전체로 알려줘'는 하루 전체, '수유 수면 전체로 알려줘'는 요청한 두 항목만 조회한다.
        Matcher qualifier = QUALIFIER.matcher(subject);
        while (qualifier.find() && qualifier.start() > 0 && !Focus.OVERVIEW.wording.matcher(subject).matches()) {
            // '수면과 수유 기록 각각'은 두 항목의 요약이다. 복합 질문에서는 '수유 기록을 각각'으로 구분한다.
            if ((!hasOtherTopic || subject.endsWith("을각각") || subject.endsWith("를각각"))
                    && Focus.FEEDING_DETAILS.wording.matcher(withoutDayPrefix(clause, subject)).matches()) {
                break;
            }
            subject = subject.substring(0, qualifier.start());
            qualifier.reset(subject);
        }
        if (clause.contains("오늘") && subject.matches(HOW_WAS_TODAY)) {
            return "하루";
        }
        return withoutDayPrefix(clause, ENDING.matcher(subject).replaceFirst(""));
    }

    private static String withoutDayPrefix(String clause, String subject) {
        // '오늘 하루'에 한해 당일로 해석하고, '최근 하루'처럼 범위가 다른 표현은 유지한다.
        if (clause.contains("오늘") && subject.startsWith("하루") && subject.length() > 2) {
            subject = subject.replaceFirst("^하루(?:동안|에)?", "");
            if (subject.isEmpty()) {
                return "하루";
            }
        }
        return subject;
    }

    private static Optional<Focus> classify(String subject) {
        // '체온도'의 '도'는 조사지만 '온도', '몇 도'에서는 단어의 일부다.
        Optional<Focus> focus = match(subject);
        Matcher particle = PARTICLE.matcher(subject);
        if (focus.isEmpty() && particle.find()) {
            subject = subject.substring(0, particle.start());
            focus = match(subject);
        }
        // 목록 끝의 '기록' 등을 떼더라도 '수면 시간'처럼 구체적인 지표가 남아야 한다.
        Matcher suffix = RECORD_SUFFIX.matcher(subject);
        if (focus.isEmpty() && suffix.find()) {
            return match(subject.substring(0, suffix.start()));
        }
        return focus;
    }

    private static boolean addRecordList(String subject, Set<Focus> topics) {
        Matcher starts = RECORD_START.matcher(subject);
        if (!starts.lookingAt()) {
            return false;
        }
        int start = 0;
        while (starts.find()) {
            if (!addRecord(subject.substring(start, starts.start()), topics)) {
                return false;
            }
            start = starts.start();
        }
        return start > 0 && addRecord(subject.substring(start), topics);
    }

    private static boolean addRecord(String item, Set<Focus> topics) {
        // 모르는 단어가 섞여 있으면 질문 전체를 거절한다. 목록의 '기록'은 전체 요약 요청이 아니다.
        Optional<Focus> focus = classify(item);
        if (focus.isEmpty() || focus.get() == Focus.OVERVIEW) {
            return false;
        }
        topics.add(focus.get());
        return true;
    }

    private static Optional<Focus> match(String subject) {
        for (Focus focus : Focus.values()) {
            if (focus.wording != null && focus.wording.matcher(subject).matches()) {
                return Optional.of(focus);
            }
        }
        return Optional.empty();
    }
}
