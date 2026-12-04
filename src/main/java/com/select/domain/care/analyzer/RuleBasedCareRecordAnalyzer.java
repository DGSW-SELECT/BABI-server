package com.select.domain.care.analyzer;

import com.select.domain.care.entity.DiaperType;
import com.select.domain.care.entity.FeedingType;
import com.select.domain.care.entity.CareRecordType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class RuleBasedCareRecordAnalyzer implements CareRecordAnalyzer {

    private static final int MAX_FEEDING_AMOUNT_ML = 5000;
    private static final int MAX_SLEEP_DURATION_MINUTES = 24 * 60;

    private static final Pattern COLON_TIME_PATTERN = Pattern.compile("(\\d{1,2}):(\\d{2})");
    private static final Pattern CLOCK_TIME_PATTERN = Pattern.compile(
            "(오전|오후|아침|점심|저녁|밤|새벽)?\\s*"
                    + "(열한|열두|한|두|세|네|다섯|여섯|일곱|여덟|아홉|열|\\d{1,2})\\s*시(?!간)"
                    + "(?:\\s*(\\d{1,2})\\s*분)?"
    );
    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:ml|미리리터|밀리리터|cc)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern HOUR_DURATION_PATTERN = Pattern.compile(
            "(\\d+)\\s*시간(?:\\s*(\\d+)\\s*분)?"
    );
    private static final Pattern MINUTE_DURATION_PATTERN = Pattern.compile(
            "(\\d+)\\s*분\\s*(?:동안|정도)?\\s*(?:낮잠|밤잠|잠|잤|수면|재웠)"
    );
    private static final Pattern SLEEP_MINUTE_DURATION_PATTERN = Pattern.compile(
            "(?:잠|잤|수면)[^0-9]{0,6}(\\d+)\\s*분"
    );
    private static final Pattern BABY_FOOD_WORD_PATTERN = Pattern.compile(
            "(?<![가-힣])(?:죽|밥)(?:을|를|이|가|은|는|도)?(?![가-힣])"
    );
    private static final Pattern TEMPERATURE_PATTERN = Pattern.compile(
            "(?<![\\d.])(3[0-9]|4[0-5])(?:[.,](\\d))?\\s*(?:도씨|도|℃|°C|도C)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TEMPERATURE_CONTEXT_PATTERN = Pattern.compile(
            "(?:체온|체열|열(?=\\s|이|은|도|인데))[^0-9.]{0,12}$"
    );
    private static final Pattern NEGATED_CRY_PATTERN = Pattern.compile(
            "안\\s*(?:울(?:음|었|고|더|린|지)?|칭얼(?:거렸|댔)?|보채(?:지|었|고)?)"
                    + "[가-힣]*|울지\\s*(?:않|못)[가-힣]*|울음\\s*없이"
    );
    private static final Pattern CRY_PATTERN = Pattern.compile("울음|울었|울고|울더|울린|칭얼|보챘|보채");
    private static final Pattern FEEDING_MEMO_CUE_PATTERN = Pattern.compile(
            "분유|모유|수유|이유식|젖병|직수|퓨레|(?<![가-힣])(?:죽|밥)(?:을|를|이|가|은|는|도)?(?![가-힣])"
    );
    private static final Pattern SLEEP_MEMO_CUE_PATTERN = Pattern.compile(
            "낮잠|밤잠|수면|잠들|잠을|잠이|잤|재웠"
    );
    private static final Pattern SLEEP_DURATION_PREFIX_PATTERN = Pattern.compile(
            "(?:\\d+\\s*시간(?:\\s*\\d+\\s*분)?|\\d+\\s*분)\\s*(?:동안|정도)?\\s*$"
    );
    private static final Pattern TEMPERATURE_MEMO_CUE_PATTERN = Pattern.compile(
            "체온|체열|(?<![가-힣])열(?=\\s|이|은|도|인데)"
    );
    private static final Pattern DIAPER_MEMO_CUE_PATTERN = Pattern.compile(
            "기저귀|응가|대변|오줌|소변|쉬야|똥"
    );
    private static final Pattern CRY_REASON_MEMO_CUE_PATTERN = Pattern.compile(
            "배고파(?:서|서요)?|배고픈|배고픔|먹고 싶(?:어서|어)|아파서|아파|통증(?:이)?|"
                    + "졸려서|졸려|졸린|잠투정(?:으로)?|기저귀(?:가)? 불편(?:해서|해)|불편해서|답답해서"
    );
    private static final Pattern CRY_COUNT_PREFIX_PATTERN = Pattern.compile("\\d+\\s*번\\s*$");
    private static final Pattern TIME_MEMO_PREFIX_PATTERN = Pattern.compile(
            "(?:오전|오후|아침|점심|저녁|밤|새벽)?\\s*"
                    + "(?:열한|열두|한|두|세|네|다섯|여섯|일곱|여덟|아홉|열|\\d{1,2})"
                    + "\\s*시(?!간)(?:\\s*\\d{1,2}\\s*분)?(?:에|부터|경)?\\s*(?:아기(?:의)?\\s*)?"
    );

    private static final Map<String, Integer> KOREAN_HOURS = Map.ofEntries(
            Map.entry("한", 1),
            Map.entry("두", 2),
            Map.entry("세", 3),
            Map.entry("네", 4),
            Map.entry("다섯", 5),
            Map.entry("여섯", 6),
            Map.entry("일곱", 7),
            Map.entry("여덟", 8),
            Map.entry("아홉", 9),
            Map.entry("열", 10),
            Map.entry("열한", 11),
            Map.entry("열두", 12)
    );

    @Override
    public List<CareRecordDraft> analyze(String transcript, LocalDateTime referenceTime) {
        if (!StringUtils.hasText(transcript)) {
            return List.of();
        }

        String text = transcript.trim();
        LocalDateTime baseTime = referenceTime == null ? LocalDateTime.now() : referenceTime;
        LocalDateTime occurredAt = parseOccurredAt(text, baseTime);
        List<CareRecordDraft> drafts = new ArrayList<>();

        Integer amountMl = parseAmountMl(text);
        if (isFeeding(text, amountMl)) {
            drafts.add(new CareRecordDraft(
                    CareRecordType.FEEDING,
                    occurredAt,
                    amountMl,
                    null,
                    parseFeedingType(text),
                    null,
                    text
            ));
        }

        if (isSleep(text)) {
            drafts.add(new CareRecordDraft(
                    CareRecordType.SLEEP,
                    occurredAt,
                    null,
                    parseDurationMinutes(text),
                    null,
                    null,
                    text
            ));
        }

        if (isDiaper(text)) {
            drafts.add(new CareRecordDraft(
                    CareRecordType.DIAPER,
                    occurredAt,
                    null,
                    null,
                    null,
                    parseDiaperType(text),
                    text
            ));
        }

        BigDecimal temperature = parseTemperature(text);
        if (temperature != null) {
            drafts.add(new CareRecordDraft(
                    CareRecordType.TEMPERATURE,
                    occurredAt,
                    null,
                    null,
                    null,
                    null,
                    text,
                    temperature,
                    null
            ));
        }

        if (isCry(text)) {
            drafts.add(new CareRecordDraft(
                    CareRecordType.CRY,
                    occurredAt,
                    null,
                    null,
                    null,
                    null,
                    text,
                    null,
                    parseCryType(text)
            ));
        }

        return drafts.stream()
                .map(draft -> withCategoryMemo(draft, text, drafts))
                .toList();
    }

    CareRecordDraft withCategoryMemo(
            CareRecordDraft draft,
            String transcript,
            List<CareRecordDraft> drafts
    ) {
        if (draft.recordType() == CareRecordType.DIAPER) {
            return draft;
        }

        int start = categoryMemoStart(transcript, draft.recordType());
        if (start < 0) {
            return draft;
        }
        int end = drafts.stream()
                .filter(other -> other.recordType() != draft.recordType())
                .mapToInt(other -> categoryMemoStart(transcript, other.recordType()))
                .filter(otherStart -> otherStart > start)
                .min()
                .orElse(transcript.length());
        String memo = transcript.substring(start, end)
                .replaceAll("^[\\s,，、;；.!?。！？]+|[\\s,，、;；.!?。！？]+$", "")
                .trim();
        return new CareRecordDraft(
                draft.recordType(), draft.occurredAt(), draft.amountMl(), draft.durationMinutes(),
                draft.feedingType(), draft.diaperType(), memo,
                draft.temperatureCelsius(), draft.cryType()
        );
    }

    private int categoryMemoStart(String transcript, CareRecordType recordType) {
        int cueStart = switch (recordType) {
            case FEEDING -> firstCueStart(FEEDING_MEMO_CUE_PATTERN, transcript, amountMlCueStart(transcript));
            case SLEEP -> sleepMemoStart(transcript);
            case TEMPERATURE -> firstCueStart(TEMPERATURE_MEMO_CUE_PATTERN, transcript,
                    firstMatchStart(TEMPERATURE_PATTERN, transcript));
            case DIAPER -> firstCueStart(DIAPER_MEMO_CUE_PATTERN, transcript, -1);
            case CRY -> cryMemoStart(transcript);
        };
        return cueStart < 0 ? -1 : includeNearbyTimePrefix(transcript, cueStart);
    }

    private int includeNearbyTimePrefix(String transcript, int cueStart) {
        int contextStart = Math.max(0, cueStart - 32);
        Matcher matcher = TIME_MEMO_PREFIX_PATTERN.matcher(transcript.substring(contextStart, cueStart));
        int timeStart = -1;
        while (matcher.find()) {
            timeStart = contextStart + matcher.start();
        }
        if (timeStart >= 0) {
            String prefix = transcript.substring(timeStart, cueStart);
            if (prefix.matches("[^.!?。！？]*") && !containsCategoryCue(prefix)) {
                return timeStart;
            }
        }
        return cueStart;
    }

    private boolean containsCategoryCue(String text) {
        return FEEDING_MEMO_CUE_PATTERN.matcher(text).find()
                || SLEEP_MEMO_CUE_PATTERN.matcher(text).find()
                || TEMPERATURE_MEMO_CUE_PATTERN.matcher(text).find()
                || DIAPER_MEMO_CUE_PATTERN.matcher(text).find()
                || CRY_PATTERN.matcher(text).find();
    }

    private int cryMemoStart(String transcript) {
        String positiveCryText = NEGATED_CRY_PATTERN.matcher(transcript)
                .replaceAll(match -> " ".repeat(match.group().length()));
        Matcher cryMatcher = CRY_PATTERN.matcher(positiveCryText);
        if (!cryMatcher.find()) {
            return -1;
        }
        int cryStart = cryMatcher.start();
        int contextStart = Math.max(0, cryStart - 24);
        Matcher reasonMatcher = CRY_REASON_MEMO_CUE_PATTERN.matcher(transcript.substring(contextStart, cryStart));
        int reasonStart = -1;
        while (reasonMatcher.find()) {
            reasonStart = contextStart + reasonMatcher.start();
        }
        int countContextStart = Math.max(0, cryStart - 12);
        Matcher countMatcher = CRY_COUNT_PREFIX_PATTERN.matcher(transcript.substring(countContextStart, cryStart));
        int countStart = countMatcher.find() ? countContextStart + countMatcher.start() : -1;
        if (reasonStart >= 0 && countStart >= 0) {
            return Math.min(reasonStart, countStart);
        }
        return reasonStart >= 0 ? reasonStart : countStart >= 0 ? countStart : cryStart;
    }

    private int sleepMemoStart(String transcript) {
        Matcher sleepMatcher = SLEEP_MEMO_CUE_PATTERN.matcher(transcript);
        if (!sleepMatcher.find()) {
            return -1;
        }
        int sleepStart = sleepMatcher.start();
        int contextStart = Math.max(0, sleepStart - 24);
        Matcher durationMatcher = SLEEP_DURATION_PREFIX_PATTERN.matcher(
                transcript.substring(contextStart, sleepStart)
        );
        return durationMatcher.find() ? contextStart + durationMatcher.start() : sleepStart;
    }

    private int amountMlCueStart(String transcript) {
        Matcher amountMatcher = AMOUNT_PATTERN.matcher(transcript);
        if (!amountMatcher.find()) {
            return -1;
        }
        int contextEnd = Math.min(transcript.length(), amountMatcher.end() + 12);
        return transcript.substring(amountMatcher.end(), contextEnd).contains("먹") ? amountMatcher.start() : -1;
    }

    private int firstCueStart(Pattern pattern, String text, int fallback) {
        int start = firstMatchStart(pattern, text);
        return start >= 0 ? start : fallback;
    }

    private int firstMatchStart(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.start() : -1;
    }

    private LocalDateTime parseOccurredAt(String text, LocalDateTime referenceTime) {
        LocalDate date = referenceTime.toLocalDate();

        if (text.contains("그저께") || text.contains("그제")) {
            date = date.minusDays(2);
        } else if (text.contains("어제")) {
            date = date.minusDays(1);
        }

        Matcher colonMatcher = COLON_TIME_PATTERN.matcher(text);
        if (colonMatcher.find()) {
            try {
                int hour = parseInt(colonMatcher.group(1));
                int minute = parseInt(colonMatcher.group(2));
                if (isValidTime(hour, minute)) {
                    return date.atTime(hour, minute);
                }
            } catch (NumberFormatException ignored) {
                // 비정상적으로 긴 숫자는 시간으로 해석하지 않는다.
            }
        }

        Matcher clockMatcher = CLOCK_TIME_PATTERN.matcher(text);
        if (clockMatcher.find()) {
            try {
                Integer hour = parseHour(clockMatcher.group(2));
                int minute = clockMatcher.group(3) == null ? 0 : parseInt(clockMatcher.group(3));
                if (hour != null && isValidTime(hour, minute)) {
                    return date.atTime(applyMeridiem(hour, clockMatcher.group(1), referenceTime), minute);
                }
            } catch (NumberFormatException ignored) {
                // 비정상적으로 긴 숫자는 시간으로 해석하지 않는다.
            }
        }

        return referenceTime;
    }

    private int applyMeridiem(int hour, String meridiem, LocalDateTime referenceTime) {
        if (meridiem == null) {
            if (hour < 12
                    && referenceTime.getHour() >= 12
                    && hour + 12 <= referenceTime.getHour()) {
                return hour + 12;
            }
            return hour;
        }

        if (meridiem.equals("오전") || meridiem.equals("아침") || meridiem.equals("새벽")) {
            return hour == 12 ? 0 : hour;
        }

        if (meridiem.equals("밤") && hour == 12) {
            return 0;
        }

        return hour < 12 ? hour + 12 : hour;
    }

    private Integer parseHour(String value) {
        if (value.chars().allMatch(Character::isDigit)) {
            return parseInt(value);
        }
        return KOREAN_HOURS.get(value);
    }

    private Integer parseAmountMl(String text) {
        Matcher matcher = AMOUNT_PATTERN.matcher(text);
        if (!matcher.find()) {
            return null;
        }

        try {
            int amount = new BigDecimal(matcher.group(1))
                    .setScale(0, RoundingMode.HALF_UP)
                    .intValueExact();
            return amount > 0 && amount <= MAX_FEEDING_AMOUNT_ML ? amount : null;
        } catch (ArithmeticException | NumberFormatException exception) {
            return null;
        }
    }

    private BigDecimal parseTemperature(String text) {
        Matcher matcher = TEMPERATURE_PATTERN.matcher(text);
        while (matcher.find()) {
            int contextStart = Math.max(0, matcher.start() - 30);
            if (!TEMPERATURE_CONTEXT_PATTERN.matcher(text.substring(contextStart, matcher.start())).find()) {
                continue;
            }
            String value = matcher.group(1)
                    + (matcher.group(2) == null ? ".0" : "." + matcher.group(2));
            BigDecimal temperature = new BigDecimal(value);
            if (temperature.compareTo(new BigDecimal("30.0")) >= 0
                    && temperature.compareTo(new BigDecimal("45.0")) <= 0) {
                return temperature;
            }
        }
        return null;
    }

    private boolean isCry(String text) {
        String positiveCryText = NEGATED_CRY_PATTERN.matcher(text).replaceAll("");
        return CRY_PATTERN.matcher(positiveCryText).find();
    }

    private String parseCryType(String text) {
        if (containsAny(text, "배고파", "배고픈", "배고픔", "먹고 싶")) {
            return "HUNGER";
        }
        if (containsAny(text, "아파", "통증", "열이 나", "열나")) {
            return "PAIN";
        }
        if (containsAny(text, "졸려", "졸린", "잠투정")) {
            return "SLEEPINESS";
        }
        if (containsAny(text, "기저귀", "불편", "답답")) {
            return "DISCOMFORT";
        }
        return "OTHER";
    }

    private Integer parseDurationMinutes(String text) {
        Matcher hourMatcher = HOUR_DURATION_PATTERN.matcher(text);
        if (hourMatcher.find()) {
            try {
                int hours = parseInt(hourMatcher.group(1));
                int extraMinutes = hourMatcher.group(2) == null ? 0 : parseInt(hourMatcher.group(2));
                int minutes = Math.addExact(Math.multiplyExact(hours, 60), extraMinutes);
                if (minutes > 0 && minutes <= MAX_SLEEP_DURATION_MINUTES) {
                    return minutes;
                }
            } catch (ArithmeticException | NumberFormatException exception) {
                return null;
            }
        }

        Matcher minuteMatcher = MINUTE_DURATION_PATTERN.matcher(text);
        if (minuteMatcher.find()) {
            Integer minutes = parseDurationPart(minuteMatcher.group(1));
            if (minutes != null) {
                return minutes;
            }
        }

        Matcher sleepMinuteMatcher = SLEEP_MINUTE_DURATION_PATTERN.matcher(text);
        if (sleepMinuteMatcher.find()) {
            Integer minutes = parseDurationPart(sleepMinuteMatcher.group(1));
            if (minutes != null) {
                return minutes;
            }
        }

        return null;
    }

    private boolean isFeeding(String text, Integer amountMl) {
        return containsAny(text, "분유", "모유", "수유", "이유식", "젖병", "직수", "퓨레")
                || containsBabyFoodWord(text)
                || (amountMl != null && text.contains("먹"));
    }

    private boolean isSleep(String text) {
        return containsAny(text, "잠을", "잠이", "잠들", "낮잠", "밤잠", "잤", "수면", "재웠");
    }

    private boolean isDiaper(String text) {
        return containsAny(text, "기저귀", "응가", "대변", "오줌", "소변", "쉬야", "똥");
    }

    private FeedingType parseFeedingType(String text) {
        if (text.contains("분유")) {
            return FeedingType.FORMULA;
        }
        if (containsAny(text, "모유", "직수")) {
            return FeedingType.BREAST_MILK;
        }
        if (containsAny(text, "이유식", "퓨레") || containsBabyFoodWord(text)) {
            return FeedingType.BABY_FOOD;
        }
        return FeedingType.OTHER;
    }

    private DiaperType parseDiaperType(String text) {
        boolean urine = containsAny(text, "오줌", "소변", "쉬야", "쉬했", "쉬 했");
        boolean stool = containsAny(text, "응가", "대변", "똥");

        if (urine && stool) {
            return DiaperType.MIXED;
        }
        if (urine) {
            return DiaperType.URINE;
        }
        if (stool) {
            return DiaperType.STOOL;
        }
        return DiaperType.OTHER;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsBabyFoodWord(String text) {
        return BABY_FOOD_WORD_PATTERN.matcher(text).find();
    }

    private boolean isValidTime(int hour, int minute) {
        return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59;
    }

    private int parseInt(String value) {
        return Integer.parseInt(value);
    }

    private Integer parseDurationPart(String value) {
        try {
            int minutes = parseInt(value);
            return minutes > 0 && minutes <= MAX_SLEEP_DURATION_MINUTES ? minutes : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
