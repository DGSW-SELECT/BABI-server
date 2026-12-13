# AI 인수인계 브리핑

## API

- `POST /babi/api/babies/{babyId}/handover-briefings`: 서울 기준 당일 기록으로 새 브리핑 생성
- `GET /babi/api/babies/{babyId}/handover-briefings/latest`: 저장된 최신 브리핑 조회
- `POST /babi/api/babies/{babyId}/handover-briefings/questions`: 인수 화면에서 오늘의 육아 기록에 대해 질문
- 인증: `Authorization: Bearer <accessToken>`

세부 권한을 저장한 보호자는 인수인계 작성과 육아 기록 조회 권한이 모두 있어야 브리핑을 생성할 수 있다.
최신 조회는 OWNER 또는 인수인계 조회 권한이 있는 활성 멤버에게 허용한다. [기능 권한 문서](baby-member-permissions.md)를 참고한다.
생성 시 수유·수면·체온·기저귀·울음의 익명 숫자 통계만 OpenAI Responses API에 전달한다.
이름, 사용자·아기 ID, 보호자 메모, 육아 기록 메모, 음성 원문은 전달하지 않는다.
생성된 `summary`의 마지막 줄은 `한 줄 정리: `로 시작하며 전체 브리핑을 한 문장으로 정리한다.
이 형식을 지키지 않은 AI 응답은 생성 실패로 처리하고 저장하지 않는다.
`store=false`, 연결 5초·응답 30초 제한, 출력 최대 1200 토큰을 적용하며 자동 재시도하지 않는다.

```text
OPENAI_API_KEY=서버_비밀_환경변수
OPENAI_MODEL=gpt-5-mini
```

키가 없거나 OpenAI가 실패·거절·불완전·빈 응답을 반환하면 HTTP 503과
`HANDOVER_BRIEFING_GENERATION_FAILED`를 반환하고 브리핑을 저장하지 않는다.
당일 기록이 없으면 OpenAI를 호출하지 않고 HTTP 404와 `NO_DAILY_CARE_RECORD`를 반환한다.
OpenAI 호출 중에는 DB 트랜잭션을 열어 두지 않으며, 저장 직전에 아기를 잠그고 쓰기 권한을 다시 확인한다.
학습용 가짜 기록과 응답은 `handover-fake` 프로필을 명시했을 때만 사용한다.

## 인수 화면에서 AI에 질문하기

보호자가 질문을 보내면 선택한 아기의 서울 기준 오늘 기록을 집계해 답한다. 먼저 브리핑을 생성할 필요는 없다.
인수인계와 육아 기록을 모두 조회할 수 있는 보호자가 사용할 수 있다. 질문이나 답변은 저장하지 않는다.

질문 전송 버튼에서 `POST /babi/api/babies/{babyId}/handover-briefings/questions`를 호출한다.
로그인할 때 받은 액세스 토큰을 Bearer 인증에 넣고 `Content-Type: application/json`으로 보낸다.
필수 입력값 `question`은 공백만으로 구성할 수 없으며 최대 300자다.

```json
{"question":"오늘 수유량은 얼마야?"}
```

성공하면 HTTP 200을 반환한다. 다음은 수유량을 두 번 측정한 날의 응답 예시다. 화면에는 `data.answer`를 표시한다.

```json
{
  "success": true,
  "message": "인수인계 질문에 답변했습니다.",
  "data": {
    "recordDate": "2026-12-13",
    "answer": "오늘 수유량을 기록한 2건의 합계는 180mL예요."
  }
}
```

수유량과 횟수, 수면 시간, 체온, 기저귀·울음 횟수 등 당일 기록에 대해 물을 수 있다. 예를 들어 `오늘 총 몇 번 수유했어?`는 오늘의 수유 횟수로, `오늘 수면 시간이 어떻게 돼?`는 완료된 수면의 총시간으로 답한다.
서버는 인식한 항목명과 익명 집계값만 AI에 전달한다. `마지막 수유가 몇 시였어?`처럼 개별 기록의 시각을 묻는 질문, 과거 날짜나 보호자 메모에 대한 질문, 의료 상담에는 `HANDOVER_QUESTION_UNSUPPORTED`를 반환한다.

| HTTP | 화면에서 처리할 내용 |
|---|---|
| 400 | 빈 입력이나 길이 초과면 입력을 수정한다. `HANDOVER_QUESTION_UNSUPPORTED`면 오늘의 기록에 대한 질문 예시를 보여 준다. |
| 401 / 403 | 각각 재로그인 또는 선택한 아기의 조회 권한을 안내한다. |
| 404 | `NO_DAILY_CARE_RECORD`면 오늘 육아 기록이 없다고 안내한다. |
| 429 | `HANDOVER_QUESTION_RATE_LIMITED`면 `Retry-After`에 지정된 초만큼 기다린 뒤 다시 질문할 수 있다. |
| 503 | `HANDOVER_QUESTION_UNAVAILABLE`면 잠시 후 다시 시도하도록 안내한다. |

질문 횟수 제한은 보호자와 아기의 조합별로 적용한다. 기본 대기 시간은 60초이며 `BABI_HANDOVER_COOLDOWN_SECONDS`로 조정한다.
기록 없음이나 AI 오류가 발생해도 이미 시작된 대기 시간은 유지된다. 브리핑 생성과 질문은 각각 따로 횟수를 계산한다.

## 생성 제한

POST /babi/api/babies/{babyId}/handover-briefings 에 적용한다.
계정 활성 상태와 아기 권한을 확인한 후, 기록 조회 전에 Redis에서 생성 시도를 예약한다.

- 기본 정책: 아기별 60초에 한 번. 같은 아기의 모든 보호자와 서버 인스턴스가 공유한다.
- 환경변수: BABI_HANDOVER_COOLDOWN_SECONDS (양의 정수, 기본 60).
- Redis의 만료 시간 포함 SET NX로 예약한다. 거부된 요청은 만료 시간을 연장하지 않는다.
- 기록 없음, AI 실패, DB 저장 실패도 예약을 유지한다. 대기 후 재시도한다.
- 제한 초과: HTTP 429, error.code = HANDOVER_BRIEFING_RATE_LIMITED.
- Retry-After 헤더는 설정된 전체 대기 시간(초)을 반환한다. 남은 시간보다 길 수 있다.
- Redis 장애 또는 결과 확인 불가: HTTP 503, error.code = HANDOVER_BRIEFING_UNAVAILABLE.
- GET /babi/api/babies/{babyId}/handover-briefings/latest 는 이 제한을 적용하지 않는다.

이 정책은 MVP 기본안이다. 프로젝트별 OpenAI 사용량·비용 제한은 배포 환경에서 별도로 설정한다.
쿨다운보다 생성 시간이 길면 다음 요청과 실행이 겹칠 수 있으므로, 장시간 실행 전체를 잠그는 기능은 아니다.
