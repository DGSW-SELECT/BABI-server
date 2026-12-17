# 일반 일정과 앱 내 알림

알림과 일정의 생성 시각은 한국 시간(Asia/Seoul)을 사용한다. 모든 경로 앞에 `/api/v1/babies/{babyId}`를 붙인다. `babyId`는 아기 목록에서 선택한 아기의 ID다.

- `Authorization: Bearer <accessToken>`을 보낸다. 쿠키 인증으로 변경 요청을 보낼 때는 기존 CSRF 절차를 따른다.
- 활성 계정과 해당 아기의 활성 멤버 자격이 필요하다. 일정 조회와 알림 조회·읽기에는 `CARE_READ`, 일정 등록·수정·삭제에는 `CARE_WRITE`를 확인한다. OWNER는 두 작업 모두 가능하다.
- 조회 권한이 있는 VIEWER도 자신의 알림을 읽음 처리할 수 있다. 일정은 변경할 수 없다.
- JSON 본문이 필요한 요청에만 `Content-Type: application/json`을 보낸다. 작성자와 알림 수신자는 서버가 결정한다.

## 일반 일정

| 메서드 | 경로 | 성공 시 HTTP 상태와 `data` |
| --- | --- | --- |
| POST | `/schedules` | 201, 등록한 일정 |
| GET | `/schedules?from=2026-12-01&to=2026-12-31` | 200, 일정 배열. 비어 있으면 `[]` |
| GET | `/schedules/{scheduleId}` | 200, 일정 한 건 |
| PATCH | `/schedules/{scheduleId}` | 200, 수정한 일정 |
| DELETE | `/schedules/{scheduleId}` | 200, `null` |

목록 조회는 시작일과 종료일이 모두 필수다. 양 끝 날짜를 포함해 최대 366일을 날짜·시간·ID 오름차순으로 조회한다.

### 등록 예시

`POST /api/v1/babies/3/schedules`

```json
{
  "title": "어린이집 상담",
  "scheduledDate": "2026-12-15",
  "scheduledTime": "10:30",
  "memo": "상담 자료 챙기기"
}
```

제목은 앞뒤 공백을 제외한 1~100자, 날짜는 `yyyy-MM-dd`, 시간은 24시간제 `HH:mm` 형식으로 필수다. 메모는 선택이며 최대 500자다. 네 항목 모두 문자열로 보낸다. 등록·수정 시 제목에 공백이나 보이지 않는 문자만 있으면 HTTP 400을 반환하며 일정과 알림은 변경되지 않는다.

```json
{
  "success": true,
  "message": "일정을 등록했습니다.",
  "data": {
    "id": 42,
    "babyId": 3,
    "authorMemberId": 7,
    "title": "어린이집 상담",
    "scheduledDate": "2026-12-15",
    "scheduledTime": "10:30",
    "memo": "상담 자료 챙기기",
    "createdAt": "2026-12-14T21:30:00"
  }
}
```

### 부분 수정 예시

`PATCH /api/v1/babies/3/schedules/42`

```json
{"scheduledTime":"11:00","memo":null}
```

시간을 11시로 변경하고 메모를 지운다. 생략한 제목·날짜와 원래 작성자는 그대로 유지된다. 메모는 빈 문자열로도 지울 수 있다. 빈 객체 또는 제목·날짜·시간에 명시한 `null`과 공백은 거부한다.

## 앱 내 알림

| 메서드 | 경로 | 성공 시 HTTP 상태와 `data` |
| --- | --- | --- |
| GET | `/notifications?page=0&size=20` | 200, 알림 목록과 미읽음 수 |
| GET | `/notifications/unread-count` | 200, 미읽음 수 |
| PATCH | `/notifications/{notificationId}/read` | 200, 한 건을 읽은 뒤 미읽음 수 |
| PATCH | `/notifications/read-all` | 200, 모두 읽은 뒤 미읽음 수 |

네 요청 모두 본문이 없다. 목록은 알림 ID 내림차순이며 `page`는 0부터 시작하고 `size`는 1~100이다. 읽음 상태와 `unreadCount`는 선택한 아기와 로그인한 멤버를 기준으로 한다.

### 목록 응답의 `data` 예시

```json
{
  "notifications": [
    {
      "id": "81",
      "scheduleId": 42,
      "type": "SCHEDULE_CREATED",
      "title": "캘린더에 일정이 등록됐어요",
      "body": "2026-12-15 10:30 · 어린이집 상담",
      "createdAt": "2026-12-14T21:30:00",
      "timeLabel": "오늘 21:30",
      "isRead": false
    }
  ],
  "unreadCount": 1,
  "page": 0,
  "size": 20,
  "hasNext": false
}
```

- 읽음 처리에는 문자열 `id`를 그대로 사용한다. 일정 상세 화면은 숫자 `scheduleId`로 조회한다.
- `body`에는 일정 날짜·시간과 제목만 들어간다. `timeLabel`은 알림 생성 시각을 `오늘 HH:mm`, `어제 HH:mm` 또는 `yyyy-MM-dd HH:mm`으로 표시한다.
- 미읽음 수 조회와 두 읽음 처리의 응답은 모두 `data`에 `{"unreadCount":0}` 같은 객체를 담는다. 이미 읽은 알림을 다시 읽어도 200을 반환한다.

### 알림이 바뀌는 시점

1. 일정 등록 시 작성자를 포함한 조회 가능 멤버에게 `SCHEDULE_CREATED` 알림이 생긴다.
2. 내용이 바뀌면 기존 알림을 새 ID의 미읽음 알림으로 교체한다. 유형은 `SCHEDULE_UPDATED`, 제목은 “캘린더 일정이 변경됐어요”다. 같은 값으로 수정하면 기존 알림과 읽음 상태를 유지한다.
3. 일정을 삭제하면 관련 알림도 사라진다. 기존 일정의 알림을 소급 생성하지 않으며 예약 알림이나 기기 푸시는 제공하지 않는다.

## 오류와 배포 확인

| HTTP | 원인 |
| --- | --- |
| 400 | 잘못된 값·조회 범위·빈 수정 요청(`VALIDATION_ERROR`) 또는 잘못된 JSON·필드 타입(`INVALID_REQUEST_BODY`) |
| 401 | 로그인 정보 누락 또는 유효하지 않은 토큰 |
| 403 | 해당 아기나 작업에 대한 권한 없음 |
| 404 | 선택한 아기에 없는 일정, 다른 멤버·다른 아기의 알림 또는 사라진 알림 |

기존 DB에는 애플리케이션 배포 전에 아래 SQL을 순서대로 적용한다. 자동 배포는 SQL을 실행하지 않는다.

1. [일반 일정 테이블 추가](../../deploy/add-baby-schedules.sql) — #98에서 이미 적용했다면 생략한다.
2. [앱 내 알림 테이블 추가](../../deploy/add-in-app-notifications.sql)

배포 후 테스트용 일정을 한 건 등록하고 알림 조회 → 한 건 읽기 → 일정 수정 → 새 알림 확인 → 일정 삭제 → 알림 제거 순서로 확인한다.

롤백 시에는 알림을 먼저 삭제하는 버전을 유지한다. 일반 일정만 지원하던 버전은 알림이 연결된 일정을 삭제할 때 외래 키 제약으로 실패할 수 있다. 운영 데이터를 임의로 삭제하지 않는다.
