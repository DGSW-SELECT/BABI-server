package com.select.domain.notification;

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
        "spring.datasource.url=jdbc:h2:mem:schedule-notifications;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class NotificationIntegrationTest {
    private static final String PRIVATE_MEMO = "private-schedule-note";

    @MockitoBean private TokenRevocationService tokenRevocationService;
    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private BabyService babies;
    @Autowired private BabyMemberRepository members;
    @Autowired private JwtProvider jwt;
    @Autowired private ObjectMapper mapper;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private Long ownerId, viewerId, viewerMemberId, babyId;
    private String schedules, inbox;

    @BeforeEach
    void fixture() {
        ownerId = user("owner");
        viewerId = user("viewer");
        babyId = babies.createBaby(new BabyCreateRequest("아기", LocalDate.of(2026, 1, 1)), ownerId).babyId();
        viewerMemberId = members.saveAndFlush(BabyMember.builder().babyId(babyId)
                .userId(viewerId).role(BabyRole.VIEWER).build()).getId();
        grantViewerRead();
        schedules = "/api/v1/babies/" + babyId + "/schedules";
        inbox = "/api/v1/babies/" + babyId + "/notifications";
    }

    @Test
    void sendsSeparateScheduleNotificationsToAuthorAndViewerWithoutMemo() throws Exception {
        assertEquals(0, list(ownerId).path("notifications").size());
        long scheduleId = schedule("정기 검진");
        var ownerEntry = onlyEntry(ownerId);
        var viewerEntry = onlyEntry(viewerId);

        assertNotEquals(ownerEntry.path("id"), viewerEntry.path("id"));
        for (var entry : new JsonNode[]{ownerEntry, viewerEntry}) {
            assertTrue(entry.path("id").isString());
            assertFalse(entry.path("id").asString().isBlank());
            assertEquals(scheduleId, entry.path("scheduleId").asLong());
            assertEquals("SCHEDULE_CREATED", entry.path("type").asString());
            assertFalse(entry.path("title").asString().isBlank());
            String body = entry.path("body").asString();
            assertTrue(body.contains("2026-12-20"), body);
            assertTrue(body.contains("10:30"), body);
            assertTrue(body.contains("정기 검진"), body);
            assertFalse(entry.has("memo"));
            assertFalse(entry.toString().contains(PRIVATE_MEMO));
            assertFalse(entry.path("createdAt").asString().isBlank());
            assertFalse(entry.path("timeLabel").asString().isBlank());
            assertTrue(entry.has("isRead"));
            assertFalse(entry.path("isRead").asBoolean());
        }
        assertUnread(1, ownerId);
        assertUnread(1, viewerId);
    }

    @Test
    void viewerCanReadOneOrAllIdempotentlyWithoutMarkingOwnersEntries() throws Exception {
        schedule("산책");
        schedule("준비물");
        var entries = list(viewerId).path("notifications");
        String firstId = entries.get(0).path("id").asString();
        assertUnread(2, viewerId);
        for (int attempt = 0; attempt < 2; attempt++) {
            assertCount(1, mark(viewerId, "/" + firstId + "/read"));
        }
        var afterOne = list(viewerId);
        assertCount(1, afterOne);
        assertTrue(afterOne.path("notifications").get(0).path("isRead").asBoolean());
        assertFalse(afterOne.path("notifications").get(1).path("isRead").asBoolean());

        assertCount(0, mark(viewerId, "/read-all"));
        assertCount(0, mark(viewerId, "/read-all"));
        assertUnread(0, viewerId);
        for (var entry : list(viewerId).path("notifications")) {
            assertTrue(entry.path("isRead").asBoolean());
        }
        assertUnread(2, ownerId);
    }

    @Test
    void onlyActualChangesReplaceTheNotificationAndDeletingScheduleClearsIt() throws Exception {
        long id = schedule("산책");
        String path = schedules + "/" + id;
        String oldId = onlyEntry(viewerId).path("id").asString();
        assertCount(0, mark(viewerId, "/" + oldId + "/read"));

        call(200, "PATCH", path, ownerId, "{\"title\":\"산책\"}");
        var unchanged = onlyEntry(viewerId);
        assertEquals(oldId, unchanged.path("id").asString());
        assertTrue(unchanged.path("isRead").asBoolean());
        assertUnread(0, viewerId);

        call(200, "PATCH", path, ownerId, "{\"title\":\"가족 모임\",\"scheduledTime\":\"14:00\"}");
        var updated = onlyEntry(viewerId);
        assertNotEquals(oldId, updated.path("id").asString());
        assertEquals(id, updated.path("scheduleId").asLong());
        assertEquals("SCHEDULE_UPDATED", updated.path("type").asString());
        assertTrue(updated.path("body").asString().contains("가족 모임"));
        assertTrue(updated.path("body").asString().contains("14:00"));
        assertFalse(updated.toString().contains(PRIVATE_MEMO));
        assertFalse(updated.path("isRead").asBoolean());
        call(404, "PATCH", inbox + "/" + oldId + "/read", viewerId, null);
        assertUnread(1, viewerId);

        call(200, "DELETE", path, ownerId, null);
        for (Long userId : new Long[]{ownerId, viewerId}) {
            assertEquals(0, list(userId).path("notifications").size());
            assertUnread(0, userId);
        }
        call(404, "PATCH", inbox + "/" + updated.path("id").asString() + "/read", viewerId, null);
    }

    @Test
    void listsNewestFirstAndCountsUnreadAcrossAllPages() throws Exception {
        long first = schedule("첫째");
        long second = schedule("둘째");
        long third = schedule("셋째");
        var defaults = list(viewerId);
        assertEquals(0, defaults.path("page").asInt());
        assertEquals(20, defaults.path("size").asInt());

        var page = call(200, "GET", inbox + "?page=0&size=2", viewerId, null);
        assertCount(3, page);
        assertTrue(page.path("hasNext").asBoolean());
        assertEquals(2, page.path("notifications").size());
        assertEquals(third, page.path("notifications").get(0).path("scheduleId").asLong());
        assertEquals(second, page.path("notifications").get(1).path("scheduleId").asLong());

        var last = call(200, "GET", inbox + "?page=1&size=2", viewerId, null);
        assertCount(3, last);
        assertEquals(1, last.path("page").asInt());
        assertEquals(2, last.path("size").asInt());
        assertFalse(last.path("hasNext").asBoolean());
        assertEquals(1, last.path("notifications").size());
        assertEquals(first, last.path("notifications").get(0).path("scheduleId").asLong());
    }

    @Test
    void validatesPageAndSizeBoundaries() throws Exception {
        for (String query : new String[]{"?size=0", "?size=101", "?page=-1"}) {
            call(400, "GET", inbox + query, ownerId, null);
        }
        for (int size : new int[]{1, 100}) {
            var result = call(200, "GET", inbox + "?size=" + size, ownerId, null);
            assertEquals(size, result.path("size").asInt());
        }
    }

    @Test
    void doesNotExposeOrModifyNotificationsOfAnotherMemberOrBaby() throws Exception {
        schedule("산책");
        String ownerEntry = onlyEntry(ownerId).path("id").asString();
        call(404, "PATCH", inbox + "/" + ownerEntry + "/read", viewerId, null);

        Long otherBabyId = babies.createBaby(new BabyCreateRequest("둘째", LocalDate.of(2026, 2, 1)), ownerId).babyId();
        String otherInbox = "/api/v1/babies/" + otherBabyId + "/notifications";
        assertEquals(0, call(200, "GET", otherInbox, ownerId, null).path("notifications").size());
        call(404, "PATCH", otherInbox + "/" + ownerEntry + "/read", ownerId, null);
        assertCount(0, call(200, "PATCH", otherInbox + "/read-all", ownerId, null));
        assertUnread(1, ownerId);
        assertUnread(1, viewerId);
    }

    @Test
    void checksAuthenticationAndActiveReadPermissionOnEveryEndpoint() throws Exception {
        schedule("산책");
        String id = onlyEntry(viewerId).path("id").asString();
        assertDenied(401, null, id);
        assertDenied(403, user("outsider"), id);

        jdbc.update("DELETE FROM baby_permissions WHERE baby_member_id=?", viewerMemberId);
        assertDenied(403, viewerId, id);
        grantViewerRead();
        assertUnread(1, viewerId);

        jdbc.update("UPDATE baby_members SET removed_at=CURRENT_TIMESTAMP WHERE id=?", viewerMemberId);
        assertDenied(403, viewerId, id);
    }

    @Test
    void skipsMembersWithoutReadPermissionAtCreationTime() throws Exception {
        jdbc.update("DELETE FROM baby_permissions WHERE baby_member_id=?", viewerMemberId);
        schedule("산책");
        grantViewerRead();
        assertEquals(0, list(viewerId).path("notifications").size());
        assertUnread(0, viewerId);
        assertUnread(1, ownerId);
    }

    @Test
    void skipsWithdrawnAccountsAndHonorsManagedPermissionsOverLegacyCareAll() throws Exception {
        jdbc.update("UPDATE baby_permissions SET permission='CARE_ALL' WHERE baby_member_id=?", viewerMemberId);
        schedule("기존 권한");
        assertUnread(1, viewerId);
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,'FEATURES_MANAGED')",
                babyId, viewerMemberId);
        schedule("권한 제한");
        call(403, "GET", inbox, viewerId, null);
        grantViewerRead();
        assertUnread(1, viewerId);
        jdbc.update("UPDATE users SET status='WITHDRAWN', withdrawn_at=CURRENT_TIMESTAMP WHERE id=?", viewerId);
        schedule("탈퇴 후 일정");
        assertEquals(1L, jdbc.queryForObject("""
                SELECT COUNT(*) FROM in_app_notifications WHERE baby_id=? AND recipient_member_id=?
                """, Long.class, babyId, viewerMemberId));
        assertUnread(3, ownerId);
    }

    @Test
    void swaggerIncludesScheduleAndNotificationEndpoints() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/v3/api-docs"))
                .timeout(Duration.ofSeconds(30)).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        var document = mapper.readTree(response.body());
        var paths = document.path("paths");
        String prefix = "/api/v1/babies/{babyId}";
        var schedules = paths.path(prefix + "/schedules");
        var item = paths.path(prefix + "/schedules/{scheduleId}");
        assertTrue(schedules.has("get") && schedules.has("post"));
        assertTrue(item.has("get") && item.has("patch") && item.has("delete"));
        assertTrue(paths.path(prefix + "/notifications").has("get"));
        assertTrue(paths.path(prefix + "/notifications/unread-count").has("get"));
        assertTrue(paths.path(prefix + "/notifications/{notificationId}/read").has("patch"));
        assertTrue(paths.path(prefix + "/notifications/read-all").has("patch"));
        var schemas = document.path("components").path("schemas");
        assertTrue(schemas.path("NotificationResponse").path("properties").has("isRead"));
        assertFalse(schemas.path("ScheduleUpdateRequest").path("properties").has("memoProvided"));
    }

    private void assertDenied(int status, Long userId, String id) throws Exception {
        call(status, "GET", inbox, userId, null);
        call(status, "GET", inbox + "/unread-count", userId, null);
        call(status, "PATCH", inbox + "/" + id + "/read", userId, null);
        call(status, "PATCH", inbox + "/read-all", userId, null);
    }

    private void grantViewerRead() {
        jdbc.update("INSERT INTO baby_permissions(baby_id,baby_member_id,permission) VALUES (?,?,'CARE_READ')",
                babyId, viewerMemberId);
    }

    private Long user(String nickname) {
        return users.saveAndFlush(User.builder().email(UUID.randomUUID() + "@example.invalid")
                .passwordHash("unused-test-hash").nickname(nickname).build()).getId();
    }

    private long schedule(String title) throws Exception {
        String body = mapper.writeValueAsString(Map.of("title", title, "scheduledDate", "2026-12-20",
                "scheduledTime", "10:30", "memo", PRIVATE_MEMO));
        return call(201, "POST", schedules, ownerId, body).path("id").asLong();
    }

    private JsonNode list(Long userId) throws Exception {
        return call(200, "GET", inbox, userId, null);
    }

    private JsonNode onlyEntry(Long userId) throws Exception {
        var entries = list(userId).path("notifications");
        assertEquals(1, entries.size());
        return entries.get(0);
    }

    private JsonNode mark(Long userId, String suffix) throws Exception {
        return call(200, "PATCH", inbox + suffix, userId, null);
    }

    private void assertUnread(int expected, Long userId) throws Exception {
        assertCount(expected, call(200, "GET", inbox + "/unread-count", userId, null));
    }

    private void assertCount(int expected, JsonNode data) {
        assertTrue(data.has("unreadCount"));
        assertEquals(expected, data.path("unreadCount").asInt());
    }

    private JsonNode call(int status, String method, String path, Long userId, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json");
        if (userId != null) request.header("Authorization", "Bearer " + jwt.createAccessToken(userId.toString()));
        var response = client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), method + " " + path + " " + response.body());
        if (status >= 400) return null;
        var result = mapper.readTree(response.body());
        assertTrue(result.path("success").asBoolean(), response.body());
        return result.path("data");
    }
}
