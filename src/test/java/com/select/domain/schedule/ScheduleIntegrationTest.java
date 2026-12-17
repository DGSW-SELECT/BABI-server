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
        assertEquals(0, mapper.readTree(empty.body()).path("data").size());
    }

    @Test
    void deniesUnauthorizedAccess() throws Exception {
        String body = "{\"title\":\"병원\",\"scheduledDate\":\"2026-11-08\",\"scheduledTime\":\"10:00\"}";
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
