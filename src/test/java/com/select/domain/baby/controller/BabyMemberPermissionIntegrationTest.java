package com.select.domain.baby.controller;

import com.select.domain.baby.entity.Baby;
import com.select.domain.baby.entity.BabyFeature;
import com.select.domain.baby.entity.BabyMember;
import com.select.domain.baby.entity.BabyPermission;
import com.select.domain.baby.entity.BabyRole;
import com.select.domain.baby.repository.BabyMemberRepository;
import com.select.domain.baby.repository.BabyPermissionRepository;
import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.user.entity.User;
import com.select.domain.user.repository.UserRepository;
import com.select.global.security.jwt.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import static com.select.domain.baby.entity.BabyFeature.Level.NONE;
import static com.select.domain.baby.entity.BabyFeature.Level.READ;
import static com.select.domain.baby.entity.BabyFeature.Level.WRITE;
import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
        "spring.datasource.url=jdbc:h2:mem:baby-member-permissions;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE")
class BabyMemberPermissionIntegrationTest {
    @Autowired UserRepository users;
    @Autowired BabyRepository babies;
    @Autowired BabyMemberRepository members;
    @Autowired BabyPermissionRepository permissions;
    @Autowired JwtProvider jwt;
    @Autowired ObjectMapper json;
    @LocalServerPort int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private Long owner;
    private Long guardian;
    private Long baby;
    private String group;
    private String apiGroup;
    private String handover;

    @BeforeEach
    void setUp() {
        owner = user();
        guardian = user();
        baby = baby(owner);
        member(baby, guardian, BabyRole.GUARDIAN);
        group = "/babies/" + baby;
        apiGroup = "/api/v1" + group;
        handover = "/babi/api" + group;
    }

    @Test
    void ownerCanEnableGrowthReadAndDisableAllOtherFeaturesForOneMembership() throws Exception {
        Long otherBaby = baby(owner);
        member(otherBaby, guardian, BabyRole.GUARDIAN);
        Long anotherGuardian = user();
        member(baby, anotherGuardian, BabyRole.GUARDIAN);

        JsonNode before = request(200, "GET", permissionPath(baby, guardian), owner, null).path("data");
        assertFalse(before.path("managed").asBoolean());
        assertTrue(before.path("permissions").path("HANDOVER").path("write").asBoolean());

        JsonNode saved = put(Map.of(BabyFeature.GROWTH, READ));
        assertTrue(saved.path("managed").asBoolean());
        assertTrue(saved.path("permissions").path("GROWTH").path("read").asBoolean());
        assertFalse(saved.path("permissions").path("GROWTH").path("write").asBoolean());
        assertEquals(saved, request(200, "GET", permissionPath(baby, guardian), owner, null).path("data"));
        Long memberId = members.findByBabyIdAndUserId(baby, guardian).orElseThrow().getId();
        assertFalse(permissions.findCodes(baby, memberId).contains(BabyPermission.CARE_ALL));

        request(200, "GET", group + "/growth-chart", guardian, null);
        request(200, "GET", group + "/growth-records", guardian, null);
        request(403, "POST", group + "/growth-records", guardian,
                Map.of("measuredDate", LocalDate.now().toString(), "heightCm", 70));
        request(403, "GET", apiGroup + "/records?date=" + LocalDate.now(), guardian, null);
        request(403, "GET", apiGroup + "/voice-records/1", guardian, null);
        request(403, "GET", handover + "/handover-memos/latest", guardian, null);
        request(403, "GET", handover + "/handover-briefings/latest", guardian, null);
        request(403, "GET", group + "/vaccination-history", guardian, null);
        request(403, "GET", group + "/daily-reports/" + LocalDate.now(), guardian, null);
        request(200, "GET", "/babies/" + otherBaby + "/growth-chart", guardian, null);
        request(200, "GET", apiGroup + "/records?date=" + LocalDate.now(), anotherGuardian, null);

        put(Map.of());
        request(403, "GET", group + "/growth-chart", guardian, null);
        request(200, "GET", group + "/growth-chart", owner, null);
    }

    @Test
    void guardianNeedsBothVoiceAndCareWriteForCombinedSave() throws Exception {
        put(Map.of(BabyFeature.VOICE, WRITE, BabyFeature.HANDOVER, WRITE));
        Map<String, String> body = Map.of("transcript", "분유 120ml 먹였어요.");
        request(201, "POST", apiGroup + "/voice-records", guardian, body);
        request(403, "POST", "/api/voice-records?babyId=" + baby, guardian, body);
        request(200, "POST", handover + "/handover-memos", guardian, Map.of("content", "다음 수유 시간 확인"));
        request(403, "POST", handover + "/handover-briefings", guardian, null);

        put(Map.of(BabyFeature.VOICE, WRITE, BabyFeature.CARE, WRITE));
        request(201, "POST", "/api/voice-records?babyId=" + baby, guardian, body);
        request(403, "GET", handover + "/handover-memos/latest", guardian, null);
    }

    @Test
    void rejectsPermissionChangesFromNonOwnersAndForInvalidTargets() throws Exception {
        String path = permissionPath(baby, guardian);
        Map<String, ?> allDisabled = fullPermissions(Map.of());
        request(401, "GET", path, null, null);
        request(403, "GET", path, guardian, null);
        request(403, "PUT", path, guardian, allDisabled);
        request(403, "PUT", permissionPath(baby, owner), owner, allDisabled);

        Long otherUser = user();
        member(baby(owner), otherUser, BabyRole.GUARDIAN);
        request(404, "PUT", permissionPath(baby, otherUser), owner, allDisabled);
        request(400, "PUT", path, owner, Map.of("permissions", Map.of("GROWTH", "READ")));

        Long viewer = user();
        member(baby, viewer, BabyRole.VIEWER);
        request(400, "PUT", permissionPath(baby, viewer), owner, fullPermissions(Map.of(BabyFeature.GROWTH, WRITE)));
        request(200, "PUT", permissionPath(baby, viewer), owner, fullPermissions(Map.of(BabyFeature.GROWTH, READ)));
        request(200, "GET", group + "/growth-chart", viewer, null);

        request(200, "DELETE", group + "/members/me", guardian, null);
        request(404, "PUT", path, owner, allDisabled);
    }

    @Test
    void legacyViewerCanReadGrowthButCannotCreateRecords() throws Exception {
        Long viewer = user();
        member(baby, viewer, BabyRole.VIEWER);

        JsonNode data = request(200, "GET", permissionPath(baby, viewer), owner, null).path("data");
        assertFalse(data.path("managed").asBoolean());
        assertTrue(data.path("permissions").path("GROWTH").path("read").asBoolean());
        assertFalse(data.path("permissions").path("GROWTH").path("write").asBoolean());
        request(200, "GET", group + "/growth-chart", viewer, null);
        JsonNode rejected = request(403, "POST", group + "/growth-records", viewer,
                Map.of("measuredDate", LocalDate.now().toString(), "heightCm", 70));
        assertEquals("ACCESS_DENIED", rejected.path("error").path("code").asText());
    }

    @Test
    void transferredOwnerReturnsToPreviouslyConfiguredPermissions() throws Exception {
        put(Map.of(BabyFeature.GROWTH, READ));

        request(200, "PATCH", group + "/members/owner", owner, Map.of("newOwnerUserId", guardian));
        request(200, "GET", apiGroup + "/records?date=" + LocalDate.now(), guardian, null);
        request(403, "PUT", permissionPath(baby, guardian), owner, fullPermissions(Map.of()));
        request(200, "PATCH", group + "/members/owner", guardian, Map.of("newOwnerUserId", owner));

        request(200, "GET", group + "/growth-chart", guardian, null);
        request(403, "GET", apiGroup + "/records?date=" + LocalDate.now(), guardian, null);
    }

    @Test
    void reportAndVaccinationWritingCanBeGrantedIndependently() throws Exception {
        String date = LocalDate.now().toString();
        var report = Map.of("reportDate", date, "summary", "오늘 기록");
        put(Map.of(BabyFeature.REPORT, WRITE, BabyFeature.VACCINATION, READ));
        request(201, "POST", group + "/daily-reports", guardian, report);
        request(200, "GET", group + "/vaccination-history", guardian, null);
        request(403, "DELETE", group + "/vaccination-schedules/1", guardian, null);

        put(Map.of(BabyFeature.REPORT, READ, BabyFeature.VACCINATION, WRITE));
        request(200, "GET", group + "/daily-reports/" + date, guardian, null);
        request(403, "DELETE", group + "/daily-reports/" + date, guardian, null);
        request(404, "DELETE", group + "/vaccination-schedules/9223372036854775807", guardian, null);
    }

    private JsonNode put(Map<BabyFeature, BabyFeature.Level> changes) throws Exception {
        return request(200, "PUT", permissionPath(baby, guardian), owner, fullPermissions(changes)).path("data");
    }

    private Map<String, ?> fullPermissions(Map<BabyFeature, BabyFeature.Level> changes) {
        var levels = new EnumMap<BabyFeature, BabyFeature.Level>(BabyFeature.class);
        for (BabyFeature feature : BabyFeature.values()) levels.put(feature, changes.getOrDefault(feature, NONE));
        return Map.of("permissions", levels);
    }

    private String permissionPath(Long babyId, Long userId) {
        return "/babies/" + babyId + "/members/" + userId + "/permissions";
    }

    private Long user() {
        return users.saveAndFlush(User.builder().email(UUID.randomUUID() + "@example.invalid")
                .nickname("보호자").passwordHash("test-hash").build()).getId();
    }

    private Long baby(Long ownerId) {
        Long babyId = babies.saveAndFlush(Baby.builder().name("테스트 아기")
                .birthDate(LocalDate.now().minusMonths(10)).createdByUserId(ownerId).build()).getId();
        member(babyId, ownerId, BabyRole.OWNER);
        return babyId;
    }

    private void member(Long babyId, Long userId, BabyRole role) {
        BabyMember member = members.saveAndFlush(BabyMember.builder().babyId(babyId).userId(userId).role(role).build());
        permissions.saveAndFlush(new BabyPermission(babyId, member.getId(), BabyPermission.CARE_ALL));
    }

    private JsonNode request(int status, String method, String path, Long userId, Object body) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(5));
        if (userId != null) req.header("Authorization", "Bearer " + jwt.createAccessToken(userId.toString()));
        if (body != null) req.header("Content-Type", "application/json");
        var payload = body == null ? HttpRequest.BodyPublishers.noBody() :
                HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
        var response = http.send(req.method(method, payload).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), method + " " + path + " " + response.body());
        return json.readTree(response.body());
    }
}
