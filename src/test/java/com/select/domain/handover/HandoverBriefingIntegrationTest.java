package com.select.domain.handover;

import com.select.domain.baby.entity.BabyMember;
import com.select.domain.baby.entity.BabyPermission;
import com.select.domain.baby.entity.BabyRole;
import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.request.BabyCreateRequest;
import com.select.domain.baby.service.BabyService;
import com.select.domain.handover.exception.HandoverBriefingGenerationException;
import com.select.domain.handover.repository.HandoverBriefingRepository;
import com.select.domain.handover.service.HandoverBriefingGenerator;
import com.select.domain.report.dto.response.DailyReportFacts;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.global.security.jwt.JwtProvider;
import com.select.global.security.jwt.TokenRevocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:handover-briefing;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class HandoverBriefingIntegrationTest {

    private static final String FEEDING_QUESTION = "{\"question\":\"오늘 수유량은 얼마야?\"}";
    private static final String FEEDING_COUNT_QUESTION = "{\"question\":\"오늘 총 몇 번 수유했어?\"}";
    private static final String FEEDING_DETAILS_QUESTION = "{\"question\":\"수유기록을 각각 보여줘\"}";
    private static final String OVERVIEW_QUESTION = "{\"question\":\"하루 기록을 정리해 주세요\"}";
    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");

    @LocalServerPort private int port;
    @Autowired private UserRepository users;
    @Autowired private BabyService babies;
    @Autowired private BabyMemberRepository members;
    @Autowired private HandoverBriefingRepository briefings;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JwtProvider jwt;
    @Autowired private ObjectMapper mapper;
    @MockitoBean private HandoverBriefingGenerator generator;
    @MockitoBean private TokenRevocationService tokenRevocations;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private Long ownerId;
    private Long writerId;
    private Long readerId;
    private Long outsiderId;
    private Long babyId;
    private Long writerMemberId;
    private Long readerMemberId;

    @BeforeEach
    void setUp() {
        ownerId = createUser("owner");
        writerId = createUser("writer");
        readerId = createUser("reader");
        outsiderId = createUser("outsider");
        babyId = babies.createBaby(new BabyCreateRequest("아기", LocalDate.of(2026, 1, 1)), ownerId).babyId();
        writerMemberId = addMember(writerId, BabyRole.GUARDIAN, "CARE_WRITE");
        readerMemberId = addMember(readerId, BabyRole.VIEWER, "CARE_READ");
        when(generator.generate(any())).thenReturn("한 줄 정리: 오늘 수유 기록을 확인했습니다.");
    }

    @Test
    void createsBriefingFromOnlySelectedBabysTodayFactsAndPersistsIt() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        Long otherBabyId = babies.createBaby(
                new BabyCreateRequest("다른 아기", LocalDate.of(2026, 2, 1)), outsiderId).babyId();
        insertDiaper(start.plusMinutes(30));
        insertFeeding(babyId, start.minusSeconds(1), 900);
        insertFeeding(babyId, start, 120);
        insertFeeding(babyId, end, 800);
        insertFeeding(otherBabyId, start.plusHours(1), 700);
        jdbc.update("INSERT INTO sleep_records(baby_id,sleep_start_at,sleep_end_at) VALUES (?,?,?)",
                babyId, Timestamp.valueOf(start.minusHours(1)), Timestamp.valueOf(start.plusHours(1)));
        jdbc.update("INSERT INTO temperature_records(baby_id,temperature_celsius,measured_at) VALUES (?,36.5,?)",
                babyId, Timestamp.valueOf(start.plusHours(2)));
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return "한 줄 정리: 수유와 수면, 체온 기록이 있습니다.";
        }).when(generator).generate(any());

        HttpResponse<String> response = request("POST", briefingUrl(), ownerId);
        HttpResponse<String> repeatedResponse = request("POST", briefingUrl(), ownerId);

        assertStatus(200, response);
        assertStatus(200, repeatedResponse);
        String summary = mapper.readTree(response.body()).path("data").path("summary").asString();
        assertEquals("""
                울음: 기록 없음
                수면: 1회 · 1시간
                체온: 1회 · 36.5°C
                수유: 1회 · 총 120mL
                한 줄 정리: 수유와 수면, 체온 기록이 있습니다.""", summary);
        ArgumentCaptor<DailyReportFacts> facts = ArgumentCaptor.forClass(DailyReportFacts.class);
        verify(generator, times(2)).generate(facts.capture());
        assertEquals(today, facts.getValue().date());
        assertEquals(1, facts.getValue().feedingCount());
        assertEquals(120, facts.getValue().totalFeedingMl());
        assertEquals(1, facts.getValue().completedSleepCount());
        assertEquals(60, facts.getValue().completedSleepMinutes());
        assertEquals(1, facts.getValue().temperatureCount());
        assertEquals(36.5, facts.getValue().averageTemperatureCelsius());
        var saved = briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).orElseThrow();
        assertEquals("COMPLETED", saved.getStatus());
        assertEquals(today.atStartOfDay(), saved.getPeriodStart());
        assertNotNull(saved.getPeriodEnd());
        assertEquals(summary, saved.getSummary());

        insertFeeding(babyId, start.plusHours(3), 200);
        var latest = request("GET", briefingUrl() + "/latest", readerId);
        assertStatus(200, latest);
        assertEquals(summary, mapper.readTree(latest.body()).path("data").path("summary").asString());
    }

    @Test
    void previewsOnlySelectedBabysTodayRecordsBeforeTheFirstDelivery() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeedingsAcrossBabiesAndDates(today);
        insertDiaper(today.atTime(8, 0));
        jdbc.update("INSERT INTO cry_records(baby_id,occurred_at) VALUES (?,?)",
                babyId, Timestamp.valueOf(today.atTime(9, 30)));
        jdbc.update("INSERT INTO sleep_records(baby_id,sleep_start_at) VALUES (?,?)",
                babyId, Timestamp.valueOf(today.atTime(10, 0)));

        var response = request("GET", briefingUrl() + "/latest", readerId);

        assertStatus(200, response);
        var data = mapper.readTree(response.body()).path("data");
        assertEquals(today.toString(), data.path("briefingDate").asString());
        assertEquals("""
                오늘 기록 미리보기 · 아직 전달된 브리핑이 없습니다.
                울음: 1회
                수면: 진행 중 1건
                체온: 기록 없음
                수유: 1회 · 총 120mL""", data.path("summary").asString());
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
        verifyNoInteractions(generator);
    }

    @Test
    void handoverReadAloneAllowsSavedBriefingsButNotAPreviewOfLiveRecords() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeeding(babyId, today.atTime(8, 0), 120);
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, BabyPermission.FEATURES_MANAGED);
        jdbc.update("UPDATE baby_permissions SET permission='HANDOVER_READ' WHERE baby_member_id=? AND permission='CARE_READ'",
                readerMemberId);

        var before = request("GET", briefingUrl() + "/latest", readerId);
        assertStatus(404, before);
        assertEquals("HANDOVER_BRIEFING_NOT_FOUND", mapper.readTree(before.body()).path("error").path("code").asString());
        insertBriefing(today, today.atTime(7, 0), "저장한 브리핑");
        var after = request("GET", briefingUrl() + "/latest", readerId);
        assertStatus(200, after);
        assertEquals("저장한 브리핑", mapper.readTree(after.body()).path("data").path("summary").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void diapersAloneDoNotTriggerABriefingButRemainAvailableForDirectQuestions() throws Exception {
        insertDiaper(LocalDate.now(SEOUL_ZONE).atTime(10, 0));

        var preview = request("GET", briefingUrl() + "/latest", readerId);
        assertStatus(404, preview);
        assertEquals("HANDOVER_BRIEFING_NOT_FOUND", mapper.readTree(preview.body()).path("error").path("code").asString());
        var create = request("POST", briefingUrl(), ownerId);
        assertStatus(404, create);
        assertEquals("NO_DAILY_CARE_RECORD", mapper.readTree(create.body()).path("error").path("code").asString());
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());

        var answer = ask(ownerId, "{\"question\":\"기저귀 몇 번 갈았어?\"}");
        assertStatus(200, answer);
        assertEquals("오늘 기저귀 교체 기록은 1회입니다.", mapper.readTree(answer.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void latestMakesAllFourOldCardsReadableWithoutRewritingStoredText() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        String saved = """
                - 수유: 기록 0회
                - 수면: 진행 중 1회
                - 체온: 측정 기록 없음
                + 기저귀: 기록 0회
                - 울음: 기록 0회
                한 줄 정리: 수면 중입니다.""";
        insertBriefing(today, today.atTime(7, 0), saved);

        var latest = request("GET", briefingUrl() + "/latest", readerId);

        assertStatus(200, latest);
        assertEquals("""
                수유: 기록 0회
                수면: 진행 중 1회
                체온: 측정 기록 없음
                울음: 기록 0회
                한 줄 정리: 수면 중입니다.""", mapper.readTree(latest.body()).path("data").path("summary").asString());
        assertEquals(saved, briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).orElseThrow().getSummary());
        verifyNoInteractions(generator);
    }

    @Test
    void latestHidesTheOldDiaperCardWithoutChangingTheSavedBriefing() throws Exception {
        LocalDate yesterday = LocalDate.now(SEOUL_ZONE).minusDays(1);
        String stored = "수유: 2회 · 총 240mL\n기저귀: 1회\n한 줄 정리: 수유와 기저귀 기록이 있습니다.";
        insertBriefing(yesterday, yesterday.atTime(18, 0), stored);

        var latest = request("GET", briefingUrl() + "/latest", readerId);

        assertStatus(200, latest);
        var data = mapper.readTree(latest.body()).path("data");
        assertEquals(yesterday.toString(), data.path("briefingDate").asString());
        assertEquals("이전 전달 내용 · " + yesterday + "\n수유: [" + yesterday + "] 2회 · 총 240mL\n한 줄 정리: 수유 2회 · 총 240mL",
                data.path("summary").asString());
        assertEquals(stored, briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).orElseThrow().getSummary());
        verifyNoInteractions(generator);
    }

    @Test
    void todayPreviewTakesPriorityOverOlderDeliveryOnlyForCareReaders() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        LocalDate yesterday = today.minusDays(1);
        String saved = "수유: 2회 · 총 150mL\n한 줄 정리: 수유 기록이 있습니다.";
        insertBriefing(yesterday, yesterday.atTime(18, 0), saved);
        insertFeeding(babyId, today.atTime(9, 0), 99);

        var latest = request("GET", briefingUrl() + "/latest", readerId);
        assertStatus(200, latest);
        var data = mapper.readTree(latest.body()).path("data");
        assertEquals(today.toString(), data.path("briefingDate").asString());
        assertTrue(data.path("summary").asString().contains("수유: 1회 · 총 99mL"));
        assertFalse(data.path("summary").asString().contains("150mL"));

        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, BabyPermission.FEATURES_MANAGED);
        jdbc.update("UPDATE baby_permissions SET permission='HANDOVER_READ' WHERE baby_member_id=? AND permission='CARE_READ'",
                readerMemberId);
        var restricted = request("GET", briefingUrl() + "/latest", readerId);
        assertStatus(200, restricted);
        var historical = mapper.readTree(restricted.body()).path("data");
        assertEquals(yesterday.toString(), historical.path("briefingDate").asString());
        assertFalse(historical.path("summary").asString().contains("99mL"));
        assertTrue(historical.path("summary").asString().contains("150mL"));
        assertEquals(saved, briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).orElseThrow().getSummary());
        verifyNoInteractions(generator);
    }

    @Test
    void noBriefingAndNoRecordsTodayStillReturnNotFound() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atStartOfDay().minusSeconds(1), 90);
        var response = request("GET", briefingUrl() + "/latest", ownerId);
        assertStatus(404, response);
        assertEquals("HANDOVER_BRIEFING_NOT_FOUND", mapper.readTree(response.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void aiFailureDoesNotPublishThePreviewAsABriefing() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 120);
        when(generator.generate(any())).thenThrow(new HandoverBriefingGenerationException());

        var response = request("POST", briefingUrl(), ownerId);
        assertStatus(503, response);
        assertEquals("HANDOVER_BRIEFING_GENERATION_FAILED",
                mapper.readTree(response.body()).path("error").path("code").asString());
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @Test
    void actionSpecificPermissionsProtectGenerationAndLatestRead() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 100);
        assertStatus(200, request("POST", briefingUrl(), writerId));
        assertStatus(403, request("GET", briefingUrl() + "/latest", writerId));
        assertStatus(403, request("POST", briefingUrl(), readerId));
        assertStatus(200, request("GET", briefingUrl() + "/latest", readerId));
        assertStatus(403, request("POST", briefingUrl(), outsiderId));
        assertStatus(403, request("GET", briefingUrl() + "/latest", outsiderId));
        assertStatus(401, request("GET", briefingUrl() + "/latest", null));
    }

    @Test
    void noRecordsReturns404WithoutCallingAiOrSavingBriefing() throws Exception {
        HttpResponse<String> response = request("POST", briefingUrl(), ownerId);

        assertStatus(404, response);
        assertEquals("NO_DAILY_CARE_RECORD",
                mapper.readTree(response.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @Test
    void revokedMembershipDuringAiCallPreventsSaving() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 100);
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", writerMemberId);
            return "저장되면 안 되는 브리핑";
        }).when(generator).generate(any());

        assertStatus(403, request("POST", briefingUrl(), writerId));
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @Test
    void latestReadUsesIdAsTieBreakerWhenGenerationTimesAreEqual() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        LocalDateTime generatedAt = today.atTime(18, 0);
        insertBriefing(today, generatedAt, "첫 번째 브리핑");
        insertBriefing(today, generatedAt, "두 번째 브리핑");

        HttpResponse<String> response = request("GET", briefingUrl() + "/latest", ownerId);

        assertStatus(200, response);
        assertEquals("두 번째 브리핑", mapper.readTree(response.body()).path("data").path("summary").asString());
    }

    @Test
    void removedMemberAndOtherBabyCannotAccessBriefings() throws Exception {
        jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", writerMemberId);
        Long otherBabyId = babies.createBaby(
                new BabyCreateRequest("다른 아기", LocalDate.of(2026, 2, 1)), outsiderId).babyId();

        assertStatus(403, request("POST", briefingUrl(), writerId));
        assertStatus(403, request("GET", briefingUrl() + "/latest", writerId));
        assertStatus(403, request("GET",
                "/babi/api/babies/" + otherBabyId + "/handover-briefings/latest", ownerId));
        verify(generator, never()).generate(any());
    }

    @Test
    void listsEachFeedingInTimeOrderForOnlyTheSelectedBabyAndDay() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeeding(babyId, today.atTime(23, 59, 59), 90);
        insertFeedingsAcrossBabiesAndDates(today);
        jdbc.update("""
                INSERT INTO feeding_records (baby_id, feeding_type, amount_ml, occurred_at, note)
                VALUES (?, 'BREAST_MILK', NULL, ?, '비공개 메모')
                """, babyId, today.atTime(9, 5));

        var response = ask(readerId, FEEDING_DETAILS_QUESTION);

        assertStatus(200, response);
        var data = mapper.readTree(response.body()).path("data");
        assertEquals(today.toString(), data.path("recordDate").asString());
        assertEquals("""
                오늘 수유 기록 3건
                1. 00:00 · 분유 · 120mL
                2. 09:05 · 모유 · 수유량 미기록
                3. 23:59 · 분유 · 90mL""", data.path("answer").asString());
        verifyNoInteractions(generator);
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @Test
    void keepsTiedAndIdenticalFeedingsAndDistinguishesZeroFromMissing() throws Exception {
        LocalDateTime time = LocalDate.now(SEOUL_ZONE).atTime(14, 20);
        jdbc.update("""
                INSERT INTO feeding_records (baby_id, feeding_type, amount_ml, occurred_at) VALUES
                (?, 'BABY_FOOD', 0, ?), (?, NULL, NULL, ?), (?, 'OTHER', 55, ?), (?, 'OTHER', 55, ?)
                """, babyId, time, babyId, time, babyId, time, babyId, time);

        var response = ask(ownerId, FEEDING_DETAILS_QUESTION);

        assertStatus(200, response);
        assertEquals("""
                오늘 수유 기록 4건
                1. 14:20 · 이유식 · 0mL
                2. 14:20 · 종류 미기록 · 수유량 미기록
                3. 14:20 · 기타 · 55mL
                4. 14:20 · 기타 · 55mL""", mapper.readTree(response.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void returnsDetailsAlongsideRequestedStatisticsWithoutCallingAi() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(9, 30), 110);
        var response = ask(readerId, "{\"question\":\"수유 기록 한 건씩 보여주고 수면 시간도 알려줘\"}");
        assertStatus(200, response);
        assertEquals("""
                오늘 수유 기록 1건
                1. 09:30 · 분유 · 110mL
                오늘 수면 기록이 없습니다.""", mapper.readTree(response.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void keepsNoRecordsAndNoFeedingAnswersDistinct() throws Exception {
        var emptyDay = ask(ownerId, FEEDING_DETAILS_QUESTION);
        assertStatus(404, emptyDay);
        assertEquals("NO_DAILY_CARE_RECORD", mapper.readTree(emptyDay.body()).path("error").path("code").asString());

        insertDiaper(LocalDate.now(SEOUL_ZONE).atTime(7, 0));
        var noFeedings = ask(ownerId, FEEDING_DETAILS_QUESTION);
        assertStatus(200, noFeedings);
        assertEquals("오늘 수유 기록이 없습니다.",
                mapper.readTree(noFeedings.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void rejectsFeedingDetailsWithoutBothReadPermissions() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 120);
        assertStatus(401, ask(null, FEEDING_DETAILS_QUESTION));
        assertStatus(403, ask(outsiderId, FEEDING_DETAILS_QUESTION));
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, BabyPermission.FEATURES_MANAGED);
        assertStatus(403, ask(readerId, FEEDING_DETAILS_QUESTION));
        jdbc.update("UPDATE baby_permissions SET permission='HANDOVER_READ' WHERE baby_member_id=? AND permission='CARE_READ'",
                readerMemberId);
        assertStatus(403, ask(readerId, FEEDING_DETAILS_QUESTION));
        verifyNoInteractions(generator);
    }

    @Test
    void viewerCanAskAboutOnlyThisBabysTodayRecordsWithoutAnExistingBriefing() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeedingsAcrossBabiesAndDates(today);
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, BabyPermission.FEATURES_MANAGED);
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, "HANDOVER_READ");

        var response = ask(readerId, FEEDING_COUNT_QUESTION);
        var repeatedResponse = ask(readerId, FEEDING_COUNT_QUESTION);

        assertStatus(200, response);
        assertStatus(200, repeatedResponse);
        var data = mapper.readTree(response.body()).path("data");
        assertEquals("오늘 수유 기록은 1회입니다.", data.path("answer").asString());
        assertEquals(today.toString(), data.path("recordDate").asString());
        verifyNoInteractions(generator);
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            수유 수면 기록 알려줘 | 오늘 전체 수유 1회의 합계는 120mL입니다. 오늘 완료된 수면 1회의 합계는 45분입니다.
            수면 수유 체온 울음 수유 기록 다 보여줘 | 오늘 완료된 수면 1회의 합계는 45분입니다. 오늘 전체 수유 1회의 합계는 120mL입니다. 오늘 체온 기록이 없습니다. 오늘 울음 기록이 없습니다.
            """)
    void answersSpaceSeparatedTopicsFromTheSelectedBabyOnly(String question, String expected) throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeedingsAcrossBabiesAndDates(today);
        jdbc.update("INSERT INTO sleep_records(baby_id,sleep_start_at,sleep_end_at) VALUES (?,?,?)",
                babyId, today.atTime(1, 0), today.atTime(1, 45));

        var response = ask(readerId, mapper.writeValueAsString(Map.of("question", question)));

        assertStatus(200, response);
        assertEquals(expected, mapper.readTree(response.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void rejectsTheWholeListWhenAnUnsupportedRequestIsIncluded() throws Exception {
        var response = ask(readerId, "{\"question\":\"수유 수면 보호자 이름 알려줘\"}");

        assertStatus(400, response);
        assertEquals("HANDOVER_QUESTION_UNSUPPORTED",
                mapper.readTree(response.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void multipleMetricsUseOnlyThePartOfSleepThatOverlapsTodayWithoutAi() throws Exception {
        LocalDateTime midnight = LocalDate.now(SEOUL_ZONE).atStartOfDay();
        jdbc.update("INSERT INTO sleep_records(baby_id,sleep_start_at,sleep_end_at) VALUES (?,?,?)",
                babyId, Timestamp.valueOf(midnight.minusMinutes(30)), Timestamp.valueOf(midnight.plusMinutes(75)));
        jdbc.update("INSERT INTO temperature_records(baby_id,temperature_celsius,measured_at) VALUES (?,36.6,?)",
                babyId, Timestamp.valueOf(midnight.plusHours(2)));

        var response = ask(ownerId, "{\"question\":\"오늘 수면 시간과 평균 체온 알려줘\"}");

        assertStatus(200, response);
        assertEquals("오늘 완료된 수면 1회의 합계는 1시간 15분입니다. 오늘 평균 체온은 36.6°C입니다.",
                mapper.readTree(response.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void feedingCountReportsMissingFeedingsWhenOtherRecordsExistWithoutCallingAi() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        jdbc.update("INSERT INTO temperature_records(baby_id,temperature_celsius,measured_at) VALUES (?,36.5,?)",
                babyId, Timestamp.valueOf(today.atTime(8, 0)));

        var response = ask(ownerId, FEEDING_COUNT_QUESTION);

        assertStatus(200, response);
        assertEquals("오늘 수유 기록이 없습니다.", mapper.readTree(response.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            전체로 알려줘 | 오늘 수유 기록이 있습니다.
            수유 기록을 각각 보여주고 하루 기록을 정리해 주세요 | 1. 00:00 · 분유 · 120mL
            오늘 전체 요약과 체온 내역을 한 건씩 알려줘 | 오늘 체온 기록이 없습니다.
            오늘 요약해 줘 | 오늘 수유 기록이 있습니다.
            하루 기록을 정리해 주세요 | 오늘 수유 기록이 있습니다.
            오늘 총 몇 번 수유했어? 그리고 하루 기록을 정리해 주세요 | 오늘 수유 기록은 1회입니다.
            오늘 체온 몇 번 쟀어? 그리고 하루 기록을 정리해 주세요 | 오늘 체온 기록이 없습니다.
            기저귀 몇 번 갈았어? 그리고 하루 기록을 정리해 주세요 | 오늘 기저귀 교체 기록은 1회입니다.
            """)
    void overviewUsesOnlyTodaysFactsOutsideATransaction(String question, String expectedEnd) throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeedingsAcrossBabiesAndDates(today);
        insertDiaper(today.atTime(9, 0));
        doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return "오늘 수유 기록이 있습니다.";
        }).when(generator).answer(any(), anyString());

        var response = ask(readerId, mapper.writeValueAsString(Map.of("question", question)));

        assertStatus(200, response);
        String answer = mapper.readTree(response.body()).path("data").path("answer").asString();
        assertTrue(answer.contains("수유: 1회 · 총 120mL"));
        assertTrue(answer.endsWith(expectedEnd), answer);
        assertEquals(question.contains("기저귀"), answer.contains("기저귀"));
        ArgumentCaptor<DailyReportFacts> facts = ArgumentCaptor.forClass(DailyReportFacts.class);
        verify(generator).answer(facts.capture(), eq("오늘 기록의 항목별 요약"));
        assertEquals(1L, facts.getValue().feedingCount());
        assertEquals(120L, facts.getValue().totalFeedingMl());
        assertEquals(today, facts.getValue().date());
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @Test
    void onlyDiapersCannotTriggerAnAiOverview() throws Exception {
        insertDiaper(LocalDate.now(SEOUL_ZONE).atTime(8, 0));
        var response = ask(ownerId, OVERVIEW_QUESTION);
        assertStatus(404, response);
        assertEquals("NO_DAILY_CARE_RECORD", mapper.readTree(response.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void usesRecordedTemperatureWhenNarrativeContradictsIt() throws Exception {
        jdbc.update("INSERT INTO temperature_records(baby_id,temperature_celsius,measured_at) VALUES (?,36.5,?)",
                babyId, LocalDate.now(SEOUL_ZONE).atTime(7, 0));
        when(generator.generate(any())).thenReturn("한 줄 정리: 체온은 삼십칠 도입니다.");
        when(generator.answer(any(), anyString())).thenReturn("체온은 삼십칠 도입니다.");

        var response = request("POST", briefingUrl(), ownerId);
        assertStatus(200, response);
        String summary = mapper.readTree(response.body()).path("data").path("summary").asString();
        assertTrue(summary.contains("36.5°C"));
        assertFalse(summary.contains("삼십칠 도"));
        assertStatus(503, ask(readerId, OVERVIEW_QUESTION));
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isPresent());
    }

    @Test
    void combinedQuestionAndShortSleepAreAnsweredFromRecords() throws Exception {
        var start = LocalDate.now(SEOUL_ZONE).atTime(6, 0);
        jdbc.update("INSERT INTO sleep_records(baby_id,sleep_start_at,sleep_end_at) VALUES (?,?,?)",
                babyId, start, start.plusSeconds(30));

        var combined = ask(readerId, "{\"question\":\"오늘 체온, 그리고 울음 알려줘\"}");
        assertStatus(200, combined);
        assertEquals("오늘 체온 기록이 없습니다. 오늘 울음 기록이 없습니다.",
                mapper.readTree(combined.body()).path("data").path("answer").asString());
        var shortSleep = ask(readerId, "{\"question\":\"오늘 얼마나 잤어?\"}");
        assertStatus(200, shortSleep);
        assertEquals("오늘 완료된 수면 1회는 1분 미만입니다.",
                mapper.readTree(shortSleep.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void savesRecordBasedBriefingButRejectsUnverifiedOverview() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(10, 0), 83);
        when(generator.generate(any())).thenReturn("한 줄 정리: 오늘 수유는 9회, 총 999mL입니다.");
        when(generator.answer(any(), anyString())).thenReturn("오늘 수유는 아홉 번입니다.");

        var response = request("POST", briefingUrl(), ownerId);
        assertStatus(200, response);
        String summary = mapper.readTree(response.body()).path("data").path("summary").asString();
        assertTrue(summary.contains("83mL"));
        assertFalse(summary.contains("999mL"));
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isPresent());
        var answer = ask(readerId, OVERVIEW_QUESTION);
        assertStatus(503, answer);
        assertEquals("HANDOVER_QUESTION_UNAVAILABLE", mapper.readTree(answer.body()).path("error").path("code").asString());
    }

    @Test
    void bothReadPermissionsAndActiveMembershipAreRequiredBeforeCallingAi() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 120);
        assertStatus(401, ask(null, FEEDING_QUESTION));
        assertStatus(403, ask(outsiderId, FEEDING_QUESTION));
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, BabyPermission.FEATURES_MANAGED);
        assertStatus(403, ask(readerId, FEEDING_QUESTION));
        jdbc.update("UPDATE baby_permissions SET permission='HANDOVER_READ' WHERE baby_member_id=? AND permission='CARE_READ'",
                readerMemberId);
        assertStatus(403, ask(readerId, FEEDING_QUESTION));
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, "CARE_READ");
        jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", readerMemberId);
        assertStatus(403, ask(readerId, FEEDING_QUESTION));
        verifyNoInteractions(generator);
    }

    @Test
    void revokingReadAccessWhileAiIsWorkingDoesNotReturnTheAnswer() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 120);
        doAnswer(invocation -> {
            jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", readerMemberId);
            return "권한 해제 후 응답";
        }).when(generator).answer(any(), anyString());

        var response = ask(readerId, OVERVIEW_QUESTION);

        assertStatus(403, response);
        assertFalse(response.body().contains("권한 해제 후 응답"));
        verify(generator).answer(any(), eq("오늘 기록의 항목별 요약"));
    }

    @Test
    void questionValidatesMissingBlankAndOversizedTextBeforeCallingAi() throws Exception {
        assertStatus(400, ask(ownerId, "{}"));
        assertStatus(400, ask(ownerId, "{\"question\":\"   \"}"));
        assertStatus(400, ask(ownerId, mapper.writeValueAsString(Map.of("question", "가".repeat(301)))));
        verifyNoInteractions(generator);
    }

    @Test
    void unsupportedQuestionsDoNotCallAi() throws Exception {
        var response = ask(ownerId, "{\"question\":\"어제 수유량은 얼마야?\"}");

        assertStatus(400, response);
        assertEquals("HANDOVER_QUESTION_UNSUPPORTED",
                mapper.readTree(response.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);
    }

    @Test
    void noRecordsAndAiFailureReturnDifferentQuestionErrors() throws Exception {
        var noRecords = ask(ownerId, FEEDING_QUESTION);
        assertStatus(404, noRecords);
        assertEquals("NO_DAILY_CARE_RECORD", mapper.readTree(noRecords.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);

        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0), 120);
        when(generator.answer(any(), anyString())).thenThrow(new HandoverBriefingGenerationException());
        var failure = ask(ownerId, OVERVIEW_QUESTION);
        assertStatus(503, failure);
        assertEquals("HANDOVER_QUESTION_UNAVAILABLE", mapper.readTree(failure.body()).path("error").path("code").asString());
        assertTrue(briefings.findTopByBabyIdOrderByGeneratedAtDescIdDesc(babyId).isEmpty());
    }

    @Test
    void swaggerDescribesQuestionPostAndRequestBody() throws Exception {
        var response = request("GET", "/v3/api-docs", null);
        assertStatus(200, response);
        var document = mapper.readTree(response.body());
        var post = document.path("paths").path("/babi/api/babies/{babyId}/handover-briefings/questions").path("post");
        var body = post.path("requestBody");
        assertTrue(body.path("required").asBoolean());
        String schemaReference = body.path("content").path("application/json").path("schema").path("$ref").asString();
        assertTrue(schemaReference.startsWith("#/components/schemas/"));
        var schema = document.at(schemaReference.substring(1));
        assertEquals("string", schema.path("properties").path("question").path("type").asString());
    }

    @Test
    void listsTemperaturesInTimeOrderForOnlyTheSelectedBabyAndSeoulDay() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        LocalDateTime start = today.atStartOfDay();
        Long otherBabyId = babies.createBaby(
                new BabyCreateRequest("다른 아기", today.minusMonths(6)), outsiderId).babyId();
        jdbc.update("""
                INSERT INTO temperature_records (baby_id, measured_at, temperature_celsius, note) VALUES
                (?, ?, 36.7, NULL), (?, ?, 36.5, NULL), (?, ?, 37.0, '비공개 메모'),
                (?, ?, 38.1, NULL), (?, ?, 38.2, NULL), (?, ?, 38.3, NULL)
                """, babyId, today.atTime(23, 59, 59), babyId, start, babyId, today.atTime(9, 5),
                babyId, start.minusSeconds(1), babyId, start.plusDays(1), otherBabyId, start);

        assertDetailAnswer("체온 기록을 각각 보여줘", """
                오늘 체온 기록 3건
                1. 00:00 · 36.5°C
                2. 09:05 · 37.0°C
                3. 23:59 · 36.7°C""");
    }

    @Test
    void clipsOvernightSleepToTodayAndLeavesOngoingSleepOpen() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        LocalDateTime start = today.atStartOfDay();
        jdbc.update("""
                INSERT INTO sleep_records (baby_id, sleep_start_at, sleep_end_at) VALUES
                (?, ?, NULL), (?, ?, ?), (?, ?, ?), (?, ?, ?), (?, ?, NULL)
                """, babyId, today.atTime(12, 0), babyId, today.atTime(8, 5), today.atTime(9, 35),
                babyId, start.minusMinutes(30), start.plusMinutes(20),
                babyId, start.minusHours(2), start, babyId, start.plusDays(1));

        assertDetailAnswer("수면 기록을 각각 보여줘", """
                오늘 수면 기록 3건
                1. 00:00~00:20 · 20분 (오늘 구간)
                2. 08:05~09:35 · 1시간 30분
                3. 12:00~ · 진행 중""");
    }

    @Test
    void preservesTiedCryRecordsWithoutExposingRawLabelsAudioOrNotes() throws Exception {
        LocalDateTime time = LocalDate.now(SEOUL_ZONE).atTime(10, 0);
        jdbc.update("""
                INSERT INTO cry_records (baby_id, occurred_at, cry_type, audio_url, note) VALUES
                (?, ?, 'HUNGER', 'https://example.invalid/private', '비공개 메모'),
                (?, ?, '임의 입력값', NULL, NULL), (?, ?, 'PAIN', NULL, NULL)
                """, babyId, time, babyId, time, babyId, time.minusDays(1));

        assertDetailAnswer("울음 기록을 하나씩 보여줘", """
                오늘 울음 기록 2건
                1. 10:00 · 배고픔
                2. 10:00 · 유형 미기록""");
    }

    @Test
    void protectsIndividualRecordsAndReportsMissingMeasurementsToAuthorizedReaders() throws Exception {
        String body = "{\"question\":\"체온 기록을 각각 보여줘\"}";
        assertStatus(401, ask(null, body));
        assertStatus(403, ask(outsiderId, body));
        assertStatus(404, ask(readerId, body));
        jdbc.update("INSERT INTO cry_records (baby_id, occurred_at) VALUES (?, ?)",
                babyId, LocalDate.now(SEOUL_ZONE).atTime(8, 0));
        assertDetailAnswer("체온 기록을 각각 보여줘", "오늘 체온 기록이 없습니다.");
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, readerMemberId, BabyPermission.FEATURES_MANAGED);
        assertStatus(403, ask(readerId, body));
        jdbc.update("UPDATE baby_permissions SET permission='HANDOVER_READ' WHERE baby_member_id=? AND permission='CARE_READ'",
                readerMemberId);
        assertStatus(403, ask(readerId, body));
        verifyNoInteractions(generator);
    }

    @Test
    void combinesOnlyRequestedDetailsInOrderWithoutRepeatingTopics() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        jdbc.update("INSERT INTO temperature_records(baby_id, measured_at, temperature_celsius) VALUES (?, ?, 36.6)",
                babyId, today.atTime(12, 15));
        jdbc.update("INSERT INTO cry_records(baby_id, occurred_at, cry_type) VALUES (?, ?, 'SLEEPINESS')",
                babyId, today.atTime(10, 5));
        assertDetailAnswer("울음, 체온, 수면, 울음 기록을 각각 보여줘", """
                오늘 울음 기록 1건
                1. 10:05 · 졸림
                오늘 체온 기록 1건
                1. 12:15 · 36.6°C
                오늘 수면 기록이 없습니다.""");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "체온 기록을 각각 보여주고 수면 시간도 알려줘",
            "체온 기록을 한 건씩 보여주고 수면 시간도 알려줘",
            "체온 측정 내역을 하나씩 알려주고 수면 시간도 알려줘"
    })
    void keepsTemperatureDetailsAlongsideSleepTotal(String question) throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        jdbc.update("INSERT INTO temperature_records(baby_id, measured_at, temperature_celsius) VALUES (?, ?, 36.6)",
                babyId, today.atTime(12, 15));
        jdbc.update("INSERT INTO sleep_records(baby_id, sleep_start_at, sleep_end_at) VALUES (?, ?, ?)",
                babyId, today.atTime(10, 0), today.atTime(11, 15));
        assertDetailAnswer(question, """
                오늘 체온 기록 1건
                1. 12:15 · 36.6°C
                오늘 완료된 수면 1회의 합계는 1시간 15분입니다.""");
    }

    @Test
    void keepsBothRequestedListsAndDoesNotExpandUnrequestedTotals() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        insertFeeding(babyId, today.atTime(9, 0), 120);
        jdbc.update("INSERT INTO temperature_records(baby_id, measured_at, temperature_celsius) VALUES (?, ?, 36.6)",
                babyId, today.atTime(12, 15));
        assertDetailAnswer("수유 기록을 각각 보여주고 체온 기록을 각각 보여줘", """
                오늘 수유 기록 1건
                1. 09:00 · 분유 · 120mL
                오늘 체온 기록 1건
                1. 12:15 · 36.6°C""");
    }

    @Test
    void keepsSummaryInSecondClauseWhenFirstAsksForDetails() throws Exception {
        LocalDate today = LocalDate.now(SEOUL_ZONE);
        jdbc.update("INSERT INTO cry_records(baby_id, occurred_at, cry_type) VALUES (?, ?, 'SLEEPINESS')",
                babyId, today.atTime(8, 15));
        jdbc.update("INSERT INTO sleep_records(baby_id, sleep_start_at, sleep_end_at) VALUES (?, ?, ?)",
                babyId, today.atTime(10, 0), today.atTime(10, 15));
        assertDetailAnswer("울음 기록을 하나씩 알려주고 수면 기록 요약해줘", """
                오늘 울음 기록 1건
                1. 08:15 · 졸림
                오늘 완료된 수면 1회의 합계는 15분입니다.""");
    }

    @Test
    void includesZeroDurationSleepStartingExactlyTodayButNotYesterdayEndingToday() throws Exception {
        LocalDateTime start = LocalDate.now(SEOUL_ZONE).atStartOfDay();
        jdbc.update("INSERT INTO sleep_records(baby_id, sleep_start_at, sleep_end_at) VALUES (?, ?, ?), (?, ?, ?)",
                babyId, start.minusMinutes(5), start, babyId, start, start);
        assertDetailAnswer("수면 기록을 각각 알려줘", "오늘 수면 기록 1건\n1. 00:00~00:00 · 0분");
    }

    @Test
    void rejectsMixedRequestIfAnyPartIsUnsupported() throws Exception {
        insertFeeding(babyId, LocalDate.now(SEOUL_ZONE).atTime(10, 0), 90);
        var response = ask(readerId, "{\"question\":\"수유 기록을 각각 보여주고 어제 체온 기록도 한 건씩 보여줘\"}");
        assertStatus(400, response);
        assertEquals("HANDOVER_QUESTION_UNSUPPORTED",
                mapper.readTree(response.body()).path("error").path("code").asString());
        verifyNoInteractions(generator);
    }

    private void assertDetailAnswer(String question, String expected) throws Exception {
        var response = ask(readerId, mapper.writeValueAsString(Map.of("question", question)));
        assertStatus(200, response);
        assertEquals(expected, mapper.readTree(response.body()).path("data").path("answer").asString());
        verifyNoInteractions(generator);
    }

    private HttpResponse<String> ask(Long userId, String body) throws Exception {
        return request("POST", briefingUrl() + "/questions", userId, body);
    }

    private Long createUser(String nickname) {
        return users.saveAndFlush(User.builder()
                .email(UUID.randomUUID() + "@example.invalid")
                .passwordHash("unused-test-hash")
                .nickname(nickname)
                .build()).getId();
    }

    private Long addMember(Long userId, BabyRole role, String permission) {
        Long memberId = members.saveAndFlush(BabyMember.builder()
                .babyId(babyId).userId(userId).role(role).build()).getId();
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)",
                babyId, memberId, permission);
        return memberId;
    }

    private void insertFeedingsAcrossBabiesAndDates(LocalDate today) {
        LocalDateTime start = today.atStartOfDay();
        Long otherBabyId = babies.createBaby(
                new BabyCreateRequest("다른 아기", today.minusMonths(6)), outsiderId).babyId();
        insertFeeding(babyId, start.minusSeconds(1), 300);
        insertFeeding(babyId, start, 120);
        insertFeeding(babyId, start.plusDays(1), 260);
        insertFeeding(otherBabyId, start, 220);
    }

    private void insertDiaper(LocalDateTime occurredAt) {
        jdbc.update("INSERT INTO diaper_records(baby_id,diaper_type,occurred_at) VALUES (?,'URINE',?)",
                babyId, Timestamp.valueOf(occurredAt));
    }

    private void insertFeeding(Long targetBabyId, LocalDateTime occurredAt, int amountMl) {
        jdbc.update("INSERT INTO feeding_records(baby_id,feeding_type,amount_ml,occurred_at) VALUES (?,'FORMULA',?,?)",
                targetBabyId, amountMl, Timestamp.valueOf(occurredAt));
    }

    private void insertBriefing(LocalDate date, LocalDateTime generatedAt, String summary) {
        jdbc.update("""
                INSERT INTO handoff_briefings
                    (baby_id,briefing_date,period_start,period_end,summary,status,generated_at)
                VALUES (?,?,?,?,?,'COMPLETED',?)
                """, babyId, date, Timestamp.valueOf(date.atStartOfDay()), Timestamp.valueOf(generatedAt),
                summary, Timestamp.valueOf(generatedAt));
    }

    private String briefingUrl() {
        return "/babi/api/babies/" + babyId + "/handover-briefings";
    }

    private HttpResponse<String> request(String method, String path, Long userId) throws Exception {
        return request(method, path, userId, null);
    }

    private HttpResponse<String> request(String method, String path, Long userId, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15));
        if (userId != null) {
            request.header("Authorization", "Bearer " + jwt.createAccessToken(userId.toString()));
        }
        var publisher = HttpRequest.BodyPublishers.noBody();
        if (body != null) {
            request.header("Content-Type", "application/json");
            publisher = HttpRequest.BodyPublishers.ofString(body);
        }
        return client.send(request.method(method, publisher).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private void assertStatus(int expected, HttpResponse<String> response) {
        assertEquals(expected, response.statusCode(), response.body());
    }
}
