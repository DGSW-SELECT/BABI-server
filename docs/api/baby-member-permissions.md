# 보호자별 기능 권한

아기 목록에서 아기를 선택하고 `GET /babies/{babyId}/members`의 `userId`를 사용한다. 해당 아기의 활성 OWNER만 보호자의 권한을 조회하거나 변경할 수 있다. 기존 로그인 인증을 사용한다.

- `GET /babies/{babyId}/members/{userId}/permissions`로 현재 읽기·쓰기 권한을 조회한다.
- `PUT /babies/{babyId}/members/{userId}/permissions`로 여섯 기능을 한 번에 저장한다. 일부 기능만 보내면 400을 반환한다.

```json
{
  "permissions": {
    "GROWTH": "READ",
    "CARE": "WRITE",
    "VOICE": "NONE",
    "HANDOVER": "WRITE",
    "VACCINATION": "READ",
    "REPORT": "NONE"
  }
}
```

`NONE`은 접근 불가, `READ`는 조회만, `WRITE`는 조회와 작성이다. 작성 범위는 각 기능이 지원하는 등록·수정·삭제·생성·완료 처리를 따른다. `GROWTH`는 기록 조회·비교와 그래프를 함께 관리한다.

두 API 모두 공통 `ApiResponse`의 `data`에 `userId`, `role`, `managed`, `permissions`를 반환한다. `permissions`에서 각 기능의 값은 `{"read": true, "write": false}` 형태다. `managed`는 OWNER가 그 멤버의 세부 권한을 저장했는지를 나타낸다. 본문에는 역할 변경 항목이 없다.

세부 권한을 저장한 보호자가 AI 인수인계 브리핑을 생성하려면 `HANDOVER` 작성과 `CARE` 조회 권한이 필요하다. 음성 결과를 육아 기록으로 함께 저장하려면 `VOICE`와 `CARE` 작성 권한이 모두 필요하다. 저장된 브리핑을 조회하거나 메모를 쓰는 권한은 인수인계 설정을 따른다.

최초 저장 시 기존 `CARE_ALL`과 기능 권한을 새 설정으로 교체한다. 세부 설정이 없는 보호자에게는 기존 권한 규칙을 적용한다. 초대를 수락한 보호자는 기존과 같이 기본 `CARE_ALL`을 받는다. `VIEWER`는 세부 권한을 설정하기 전에도 조회만 가능하다. 기존 `CARE_ALL`이 부여된 `VIEWER`의 성장 기록 등록 요청도 `403 ACCESS_DENIED`로 거부한다. OWNER의 기능 권한은 수정할 수 없다. 다른 아기에 속한 사용자나 탈퇴한 보호자는 변경 대상이 될 수 없다. 기존 `baby_permissions` 테이블을 사용한다.

기능 요청은 서버가 직접 검증한다. 권한을 끈 기능은 화면을 통해 호출하거나 API에 직접 요청해도 403으로 거부된다. 성장 API는 아기 그룹에 속하지 않은 사용자에게 기존 404 응답을 유지한다.
