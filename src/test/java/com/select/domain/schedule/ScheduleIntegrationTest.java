package com.select.domain.schedule;

import com.select.domain.baby.entity.BabyMember;
import com.select.domain.baby.entity.BabyRole;
import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.request.BabyCreateRequest;
import com.select.domain.baby.service.BabyService;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.global.security.jwt.JwtProvider;
import com.select.global.security.jwt.TokenRevocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:schedule-records;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=validate"
})
public class ScheduleIntegrationTest {
    @MockitoBean private TokenRevocationService tokenRevocationService;
    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private BabyService babies;
    @Autowired private BabyMemberRepository members;
    @Autowired private JwtProvider jwt;
    @Autowired private ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private Long babyId, ownerId, writerId, readerId, outsiderId, ownerMemberId, writerMemberId;

    @BeforeEach
    void fixture() {
        ownerId = user("owner");
        writerId = user("writer");
        readerId = user("reader");
        outsiderId = user("outsider");
        babyId = babies.createBaby(new BabyCreateRequest("아기", LocalDate.of(2026, 1, 1)), ownerId).babyId();
        ownerMemberId = members.findByBabyIdAndUserId(babyId, ownerId).orElseThrow().getId();
        writerMemberId = member(writerId, BabyRole.GUARDIAN, "CARE_ALL");
        member(readerId, BabyRole.VIEWER, "CARE_READ");
    }

    @Test
    void savesAndListsInStableInclusiveOrderWithAuthenticatedAuthor() throws Exception {
        var later = create(writerId, "2026-11-09", "09:00", "later");
        var first = create(ownerId, "2026-11-08", "10:00", "first");
        var second = create(writerId, "2026-11-08", "10:00", "second");
        create(ownerId, "2026-11-07", "09:00", "outside");
        assertEquals(writerMemberId.longValue(), second.path("authorMemberId").asLong());
        var list = request("GET", url()+"?from=2026-11-08&to=2026-11-09", readerId, null);
        assertStatus(200, list);
        var data = mapper.readTree(list.body()).path("data");
        assertEquals(3, data.size());
        assertEquals(first.path("id"), data.get(0).path("id"));
        assertEquals(second.path("id"), data.get(1).path("id"));
        assertEquals(later.path("id"), data.get(2).path("id"));
        assertEquals("10:00", data.get(0).path("scheduledTime").asString());
        var empty = request("GET", url()+"?from=2026-12-01&to=2026-12-01", ownerId, null);
        assertEquals(0, successData(empty).size());
    }

    @Test
    void deniesUnauthorizedAccess() throws Exception {
        String body = "{\"title\":\"병원\",\"scheduledDate\":\"2026-11-08\",\"scheduledTime\":\"10:00\"}";
        assertStatus(401, request("POST", url(), null, body));
        assertStatus(401, request("GET", url()+"?from=2026-11-08&to=2026-11-08", null, null));
        assertStatus(403, request("POST", url(), readerId, body));
        assertStatus(403, request("POST", url(), outsiderId, body));
        assertStatus(403, request("GET", url()+"?from=2026-11-08&to=2026-11-08", outsiderId, null));
        jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", writerMemberId);
        assertStatus(403, request("POST", url(), writerId, body));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u00A0", "\u200B", "\u3164", " \u2060\uFEFF\t", "\u200D\uFE0F"})
    void rejectsInvisibleTitlesWithoutCreatingASchedule(String title) throws Exception {
        String body = mapper.writeValueAsString(Map.of(
                "title", title, "scheduledDate", "2026-11-08", "scheduledTime", "10:00"));
        assertStatus(400, request("POST", url(), ownerId, body));
        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM baby_schedules WHERE baby_id=?", Long.class, babyId));
    }

    @Test
    void preservesVisibleTitlesIncludingEmoji() throws Exception {
        String title = "가족 👨‍👩‍👧 일정";
        assertEquals(title, create(ownerId, "2026-11-08", "10:00", title).path("title").asString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u00A0", "\u200B", "\u3164", " \u2060\uFEFF\t", "\u200D\uFE0F"})
    void rejectsInvisibleChangesWithoutReplacingTheNotification(String title) throws Exception {
        var saved = create(ownerId, "2026-11-08", "10:00", "산책");
        String path = url() + "/" + saved.path("id").asLong();
        String inbox = "SELECT id FROM in_app_notifications WHERE baby_id=? AND recipient_member_id=?";
        var before = jdbc.queryForObject(inbox, Long.class, babyId, ownerMemberId);
        assertStatus(400, request("PATCH", path, ownerId, mapper.writeValueAsString(Map.of("title", title))));
        assertEquals(saved, successData(request("GET", path, ownerId, null)));
        assertEquals(before, jdbc.queryForObject(inbox, Long.class, babyId, ownerMemberId));
    }

    @Test
    void rejectsInvalidFieldsAndRanges() throws Exception {
        for (String body : new String[]{"{}", "{\"title\":\" \",\"scheduledDate\":\"2026-11-08\",\"scheduledTime\":\"10:00\"}",
                "{\"title\":\"x\",\"scheduledDate\":\"2026-02-30\",\"scheduledTime\":\"10:00\"}",
                "{\"title\":\"x\",\"scheduledDate\":\"2026-11-08\",\"scheduledTime\":\"10:00:00\"}",
                "{\"title\":\"x\",\"scheduledDate\":\"2026-11-08\",\"scheduledTime\":\"25:00\"}",
                mapper.writeValueAsString(Map.of("title", "x".repeat(101), "scheduledDate", "2026-11-08", "scheduledTime", "10:00")),
                mapper.writeValueAsString(Map.of("title", "x", "memo", "x".repeat(501), "scheduledDate", "2026-11-08", "scheduledTime", "10:00"))}) {
            assertStatus(400, request("POST", url(), ownerId, body));
        }
        for (String query : new String[]{"?from=2026-11-09&to=2026-11-08", "?from=0000-01-01&to=2026-11-08", "?from=bad&to=2026-11-08", "?from=2026-11-08"})
            assertStatus(400, request("GET", url()+query, ownerId, null));
    }

    @Test
    void rejectsMissingBoundariesAndNonStringValuesOnCreation() throws Exception {
        assertStatus(400, request("GET", url() + "?from=2026-11-08", ownerId, null));
        assertStatus(400, request("GET", url() + "?to=2026-11-08", ownerId, null));
        assertStatus(400, request("POST", url(), ownerId, """
                {"title":100,"scheduledDate":"2026-11-08","scheduledTime":"09:30"}
                """));
        assertStatus(400, request("POST", url(), ownerId, """
                {"title":"상담","scheduledDate":"2026-11-08","scheduledTime":"09:30","memo":true}
                """));
    }

    @Test
    void allowsAtMost366DaysCountingBothEndpoints() throws Exception {
        create(ownerId, "2028-01-01", "00:00", "첫날");
        create(ownerId, "2028-12-31", "23:59", "마지막 날");

        var year = successData(request("GET", url()+"?from=2028-01-01&to=2028-12-31", readerId, null));
        assertEquals(2, year.size());
        assertStatus(400, request("GET", url()+"?from=2028-01-01&to=2029-01-01", readerId, null));
    }

    @Test
    void preservesOmittedFieldsAndOriginalAuthorWhenAnotherCaregiverEdits() throws Exception {
        var saved = create(ownerId, "2026-11-08", "10:00", "병원 예약");
        String path = url() + "/" + saved.path("id").asLong();
        assertEquals(saved, successData(request("GET", path, readerId, null)));

        var patch = mapper.writeValueAsString(Map.of("memo", "준비물 챙기기", "authorMemberId", writerMemberId));
        var edited = successData(request("PATCH", path, writerId, patch));
        assertEquals(ownerMemberId.longValue(), edited.path("authorMemberId").asLong());
        assertEquals("병원 예약", edited.path("title").asString());
        assertEquals("준비물 챙기기", edited.path("memo").asString());

        var moved = successData(request("PATCH", path, writerId, """
                {"title":"  정기 검진  ","scheduledDate":"2026-11-09","scheduledTime":"09:30"}
                """));
        assertEquals("정기 검진", moved.path("title").asString());
        assertEquals("2026-11-09", moved.path("scheduledDate").asString());
        assertEquals("09:30", moved.path("scheduledTime").asString());
        assertEquals("준비물 챙기기", moved.path("memo").asString());
        assertEquals(0, successData(request("GET", url()+"?from=2026-11-08&to=2026-11-08", readerId, null)).size());
        var onNewDate = successData(request("GET", url()+"?from=2026-11-09&to=2026-11-09", readerId, null));
        assertEquals(moved, onNewDate.get(0));

        var cleared = successData(request("PATCH", path, writerId, "{\"memo\":null}"));
        assertTrue(cleared.path("memo").isNull());
        assertEquals(ownerMemberId.longValue(), cleared.path("authorMemberId").asLong());
        assertEquals(cleared, successData(request("GET", path, readerId, null)));
    }

    @Test
    void rejectsEmptyAndInvalidPatchesWithoutChangingSchedule() throws Exception {
        var original = create(ownerId, "2026-11-08", "10:00", "정기 검진");
        String path = url() + "/" + original.path("id").asLong();
        for (String patch : new String[]{
                "{}", "{\"title\":null}", "{\"title\":\"   \"}", "{\"title\":42}",
                "{\"scheduledDate\":null}", "{\"scheduledDate\":\"2026-02-29\"}",
                "{\"scheduledDate\":\"2026-1-01\"}", "{\"scheduledTime\":null}",
                "{\"scheduledTime\":\"24:00\"}", "{\"scheduledTime\":\"09:60\"}",
                "{\"scheduledTime\":\"9:00\"}", "{\"scheduledTime\":\"09:00:00\"}",
                mapper.writeValueAsString(Map.of("title", "x".repeat(101))),
                mapper.writeValueAsString(Map.of("title", "변경", "memo", "x".repeat(501)))}) {
            assertStatus(400, request("PATCH", path, ownerId, patch));
        }
        assertEquals(original, successData(request("GET", path, ownerId, null)));
    }

    @Test
    void rejectsUnauthenticatedOutsiderRemovedAndReadOnlyWrites() throws Exception {
        var saved = create(ownerId, "2026-11-08", "10:00", "정기 검진");
        String path = url() + "/" + saved.path("id").asLong();
        String patch = "{\"title\":\"변경\"}";
        assertStatus(401, request("GET", path, null, null));
        assertStatus(401, request("PATCH", path, null, patch));
        assertStatus(401, request("DELETE", path, null, null));

        jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", writerMemberId);
        for (Long userId : new Long[]{writerId, outsiderId}) {
            assertStatus(403, request("GET", path, userId, null));
            assertStatus(403, request("PATCH", path, userId, patch));
            assertStatus(403, request("DELETE", path, userId, null));
        }
        assertStatus(403, request("PATCH", path, readerId, patch));
        assertStatus(403, request("DELETE", path, readerId, null));
        assertEquals(saved, successData(request("GET", path, readerId, null)));
    }

    @Test
    void isolatesSchedulesEvenWhenOwnerHasAccessToBothBabies() throws Exception {
        var saved = create(ownerId, "2026-11-08", "10:00", "첫째 일정");
        Long otherId = babies.createBaby(new BabyCreateRequest("둘째", LocalDate.of(2026, 2, 1)), ownerId).babyId();
        String otherUrl = "/api/v1/babies/" + otherId + "/schedules";
        String wrongPath = otherUrl + "/" + saved.path("id").asLong();

        assertEquals(0, successData(request("GET", otherUrl+"?from=2026-11-08&to=2026-11-08", ownerId, null)).size());
        assertStatus(404, request("GET", wrongPath, ownerId, null));
        assertStatus(404, request("PATCH", wrongPath, ownerId, "{\"title\":\"변경\"}"));
        assertStatus(404, request("DELETE", wrongPath, ownerId, null));
        assertEquals(saved, successData(request("GET", url()+"/"+saved.path("id").asLong(), ownerId, null)));
    }

    @Test
    void deletedScheduleDisappearsFromListAndCannotBeAccessedAgain() throws Exception {
        var saved = create(ownerId, "2026-11-08", "10:00", "정기 검진");
        String path = url() + "/" + saved.path("id").asLong();

        assertTrue(successData(request("DELETE", path, writerId, null)).isNull());
        assertStatus(404, request("GET", path, readerId, null));
        assertStatus(404, request("PATCH", path, ownerId, "{\"title\":\"변경\"}"));
        assertStatus(404, request("DELETE", path, ownerId, null));
        assertEquals(0, successData(request("GET", url()+"?from=2026-11-08&to=2026-11-08", ownerId, null)).size());
    }

    private JsonNode successData(HttpResponse<String> response) throws Exception {
        assertStatus(200, response);
        var body = mapper.readTree(response.body());
        assertTrue(body.path("success").asBoolean(), response.body());
        assertTrue(body.has("data"), response.body());
        return body.path("data");
    }

    private String url() { return "/api/v1/babies/"+babyId+"/schedules"; }
    private JsonNode create(Long user, String date, String time, String title) throws Exception {
        var body = mapper.writeValueAsString(Map.of("title", title, "scheduledDate", date, "scheduledTime", time, "authorMemberId", ownerMemberId));
        var response = request("POST", url(), user, body);
        assertStatus(201, response);
        return mapper.readTree(response.body()).path("data");
    }

    private Long user(String nickname) {
        return users.saveAndFlush(User.builder().email(UUID.randomUUID() + "@example.invalid")
                .passwordHash("unused-test-hash").nickname(nickname).build()).getId();
    }

    private Long member(Long userId, BabyRole role, String permission) {
        Long id = members.saveAndFlush(BabyMember.builder().babyId(babyId).userId(userId).role(role).build()).getId();
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,?)", babyId, id, permission);
        return id;
    }

    private HttpResponse<String> request(String method, String path, Long userId, String body) throws Exception {
        String token = userId == null ? null : jwt.createAccessToken(userId.toString());
        return requestWithToken(method, path, token, body);
    }

    private HttpResponse<String> requestWithToken(String method, String path, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertStatus(int expected, HttpResponse<String> response) {
        assertEquals(expected, response.statusCode(), response.body());
    }

}
