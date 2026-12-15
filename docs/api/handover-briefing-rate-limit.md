# AI 인수인계 브리핑

## API

- `POST /babi/api/babies/{babyId}/handover-briefings`: 서울 기준 당일 기록으로 새 브리핑 생성
- `GET /babi/api/babies/{babyId}/handover-briefings/latest`: 오늘 전달본, 권한이 있는 오늘 기록 미리보기, 이전 전달본 순으로 조회
- `POST /babi/api/babies/{babyId}/handover-briefings/questions`: 인수 화면에서 오늘의 육아 기록에 대해 질문
- 인증: `Authorization: Bearer <accessToken>`

세부 권한을 저장한 보호자는 인수인계 작성과 육아 기록 조회 권한이 모두 있어야 브리핑을 생성할 수 있다.
최신 조회는 OWNER 또는 인수인계 조회 권한이 있는 활성 멤버에게 허용한다. [기능 권한 문서](baby-member-permissions.md)를 참고한다.

### 인수 화면의 조회 순서

1. 서울 기준 오늘 저장된 브리핑이 있으면 전달 당시의 내용을 보여 준다.
2. 오늘 전달본이 없고 인수인계와 육아 기록 조회 권한이 모두 있으면 오늘의 울음·수면·체온·수유 기록을 확인한다.
   하나라도 있으면 과거 전달본보다 오늘 미리보기를 먼저 보여 준다. HTTP 200 응답의 `data.summary` 첫 줄에
   `오늘 기록 미리보기 · 아직 전달된 브리핑이 없습니다.`를 표시한다. 조회는 AI 호출, 생성 제한 예약, 저장을 하지 않는다.
3. 오늘 미리보기를 보여 줄 수 없고 이전 전달본이 있으면 `data.briefingDate`와 본문, 카드에 이전 날짜를 표시한다.
   과거 기저귀 카드는 응답에서만 뺀다. 마지막 한 줄에 기저귀가 포함되면 당시의 나머지 카드로 한 줄을 구성한다.
   보관한 원본은 변경하지 않는다. 화면 제목도 `briefingDate`에 맞춰 표시한다.
4. 보여 줄 내용이 없으면 HTTP 404 `HANDOVER_BRIEFING_NOT_FOUND`를 반환한다.
   인수인계 조회 권한이 없으면 기록이나 브리핑 조회 전에 HTTP 403으로 거절한다.

인계 작성 화면의 ‘전달할 내용’은 보호자가 입력하는 메모다. 브리핑은 ‘이 내용으로 전달하기’를 눌러 생성한다.

### 브리핑 생성과 카드 형식

인수인계 통계는 육아 기록을 저장할 때와 같이 MySQL의 DATETIME을 LocalDateTime으로 비교한다.
선택한 아기의 서울 날짜 기준 자정부터 다음 날 자정 직전까지 조회하며 다른 기능의 DB 시간대 설정은 바꾸지 않는다.
네 항목에 기록이 없으면 기저귀 기록이 있어도 AI를 호출하지 않는다. 생성은 HTTP 404 `NO_DAILY_CARE_RECORD`,
전달 이력이 없는 최신 조회는 HTTP 404 `HANDOVER_BRIEFING_NOT_FOUND`를 반환한다.
생성 시 울음·수면·체온·수유의 익명 숫자 통계만 OpenAI Responses API에 전달한다.
이름, 사용자·아기 ID, 보호자 메모, 육아 기록 메모, 음성 원문은 전달하지 않는다.
인수 화면은 `data.summary`를 줄바꿈으로 나눠 각 항목명과 콜론으로 시작하는 첫 줄을 카드에 표시한다.
서버가 생성 시점의 통계로 울음·수면·체온·수유 네 줄을 만들고 AI가 작성한 한 문장을 마지막에 붙여 저장한다.
항목 자체가 없을 때는 `기록 없음`, 수유는 했지만 양을 기록하지 않았을 때는 `수유량 미기록`으로 구분한다.
진행 중인 수면은 완료된 수면 시간에 합산하지 않는다.
전달 이후 추가된 기록은 오늘 저장한 브리핑을 바꾸지 않는다. 항목별 질문은 질문 시점의 당일 기록을 사용한다.

```text
울음: 기록 없음
수면: 1회 · 1시간
체온: 1회 · 36.5°C
수유: 1회 · 총 120mL
한 줄 정리: 수유와 수면, 체온 기록이 있습니다.
```

생성된 `summary`의 마지막 줄은 `한 줄 정리: `로 시작하며 전체 브리핑을 한 문장으로 정리한다.
AI에는 수치 없이 기록이 있는 항목만 한 문장으로 정리하도록 요청한다.
형식이 틀리거나 숫자·한글 수량 표현(예: 두 번), 기저귀 또는 기록이 없는 항목명이 검출되면 HTTP 503으로 처리하고 저장하지 않는다.
이 검사는 표현 형식을 확인하며 문장의 의미 전체를 검증하지는 않는다.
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

## 인수 화면에서 오늘 기록에 대해 질문하기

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
    "answer": "오늘 전체 수유 2회의 합계는 180mL입니다."
  }
}
```

수유·수면·체온·기저귀·울음의 항목별 질문은 서버가 당일 기록에서 직접 답한다. 여러 항목을 함께 물으면 질문 순서대로 답한다.

| 질문 예시 | 답변 기준 |
|---|---|
| 오늘 총 몇 번 수유했어? | 수유 종류를 모두 합친 횟수 |
| 오늘 수유량은 얼마야? | 수유량이 입력된 기록의 합계와 건수. 입력하지 않은 경우와 0mL를 구분한다. |
| 오늘 체온 몇 번 측정했어? | 당일 체온 측정 횟수를 표시한다. |
| 얼마나 잤어? | 완료된 수면 중 오늘에 해당하는 시간만 합산한다. 진행 중인 기록은 따로 안내한다. |
| 체온이랑 기저귀 알려줘 | 체온 측정 횟수와 기저귀 교체 기록 횟수. 평균·최저·최고 체온은 소수 첫째 자리까지 표시한다. |
| 오늘 몇 번 울었어? | 오늘 저장된 울음 기록 횟수 |

당일에 다른 기록은 있지만 질문한 항목만 비어 있으면 HTTP 200으로 해당 기록이 없다고 안내한다.
`하루 기록을 정리해 주세요`처럼 전체 요약을 포함한 질문은 네 카드에 해당하는 익명 통계와 서버가 정한 요약 항목만 AI에 전달한다.
전체 요약은 서버가 만든 네 카드와 AI의 한 문장으로 구성한다. 수치 검증 규칙은 브리핑과 같다.
기저귀는 명시적으로 물어볼 때만 서버가 별도로 답하며 전체 요약이나 AI 입력에서 제외한다.
기저귀 기록만 있는 날에 전체 요약만 요청하면 HTTP 404 `NO_DAILY_CARE_RECORD`를 반환한다.
개별 기록의 시각, 과거 날짜, 보호자 메모, 의료 상담 등 지원하지 않는 내용이 하나라도 포함되면 `HANDOVER_QUESTION_UNSUPPORTED`를 반환한다.

| HTTP | 화면에서 처리할 내용 |
|---|---|
| 400 | 빈 입력이나 길이 초과면 입력을 수정한다. `HANDOVER_QUESTION_UNSUPPORTED`면 오늘의 기록에 대한 질문 예시를 보여 준다. |
| 401 / 403 | 각각 재로그인 또는 선택한 아기의 조회 권한을 안내한다. |
| 404 | `NO_DAILY_CARE_RECORD`면 오늘 육아 기록이 없다고 안내한다. |
| 429 | `HANDOVER_QUESTION_RATE_LIMITED`면 `Retry-After`에 지정된 초만큼 기다린 뒤 다시 질문할 수 있다. |
| 503 | `HANDOVER_QUESTION_UNAVAILABLE`면 잠시 후 다시 시도하도록 안내한다. |

질문 횟수 제한은 보호자와 아기의 조합별로 적용한다. 기본 대기 시간은 60초이며 `BABI_HANDOVER_COOLDOWN_SECONDS`로 조정한다.
기록 없음이나 AI 오류가 발생해도 이미 시작된 대기 시간은 유지된다. 브리핑 생성과 질문은 각각 따로 횟수를 계산한다.

### 인수 화면에서 질문에 답할 수 없다고 나올 때

HTTP 503이면 먼저 응답의 `error.code`를 확인한다. `AUTH_SERVICE_UNAVAILABLE`는 질문 처리 전 인증 단계에서 발생하므로 인증 로그부터 확인한다.

모든 질문은 Redis에서 요청 제한을 확인한다. 이 단계에서 실패하면 HTTP 503 `HANDOVER_QUESTION_UNAVAILABLE`를 반환한다.
전체 요약을 포함한 질문은 AI가 응답하지 못한 경우에도 같은 오류를 반환한다. 운영 담당자는 아래 명령으로 발생 시각 전후의 실패 단계를 확인한다.

```bash
sudo journalctl -u babi-server --since '15 minutes ago' --no-pager --grep='handover_ai operation=question'
```

| 로그 | 확인할 곳과 조치 |
|---|---|
| `stage=redis` | 앱과 같은 접속 설정으로 Redis 연결과 만료 시간이 있는 쓰기를 확인한다. 연결 실패면 실행 상태·주소·포트를, 쓰기 실패면 계정의 쓰기 권한과 Redis 메모리 한도를 확인한다. |
| `stage=openai`, `missing_api_key` 또는 `missing_model` | 운영 서비스가 읽는 `/etc/babi/app.env`의 `OPENAI_API_KEY`와 `OPENAI_MODEL` 설정을 확인한다. 값을 수정했다면 팀 배포 절차에 따라 서비스를 재시작해 적용한다. |
| `stage=openai`, `httpStatus=401` | 운영 프로젝트의 키가 유효하고 해당 API 호출이 허용되는지 확인한다. 폐기됐거나 프로젝트가 다른 키라면 운영 설정에서 교체한다. |
| `stage=openai`, `httpStatus=403` 또는 `404` | 프로젝트의 접근 제한과 지정한 모델 이름·이용 권한을 확인한다. |
| `stage=openai`, `httpStatus=429` | `insufficient_quota`이면 프로젝트의 잔액·사용 한도를, `rate_limit_exceeded`이면 요청 빈도를 확인한다. 원인이 분류되지 않은 429는 운영 프로젝트에서 확인한다. |
| `stage=openai`, `timeout`, `transport`, 또는 HTTP 5xx | 서버의 외부 HTTPS 연결과 공급자 상태를 확인한다. 일시 장애가 해소되면 질문 대기 시간이 지난 뒤 한 번 다시 시도한다. |
| `stage=openai`, `output_token_limit` | 공급자가 출력 토큰 한도에 도달했다. 같은 길이의 기록으로 모의 응답 테스트를 추가한 뒤 프롬프트와 출력 한도를 검토한다. |

일반 `aws` 프로필의 Redis 기본값은 `127.0.0.1:6379`이다. 해당 호스트에서 아래 명령이 차례로 `PONG`, `OK`를 반환하는지 확인한다. 두 번째 명령은 실제 예약과 같은 형태로 진단 키 하나를 쓰며, 키는 10초 뒤에 만료된다. 별도 계정이나 `discord-demo` 프로필을 사용하면 앱이 쓰는 전용 접속 설정으로 검사한다.

```bash
redis-cli -h 127.0.0.1 -p 6379 PING
redis-cli -h 127.0.0.1 -p 6379 SET "handover:question:cooldown:diagnostic:$(uuidgen)" 1 NX EX 10
```

팀에 공유할 값은 발생 시각, `stage`, `reason`, 그리고 표시된 경우 `httpStatus`다. OpenAI의 한도별 조치는 [공식 오류 코드 안내](https://developers.openai.com/api/docs/guides/error-codes)에 정리되어 있다.

## 생성 제한

POST /babi/api/babies/{babyId}/handover-briefings 에 적용한다.
계정 활성 상태와 아기 권한을 확인한 후, 기록 조회 전에 Redis에서 생성 시도를 예약한다.

- 기본 정책: 아기별 60초에 한 번. 같은 아기의 모든 보호자와 서버 인스턴스가 공유한다.
- 환경변수: BABI_HANDOVER_COOLDOWN_SECONDS (양의 정수, 기본 60).
- Redis의 만료 시간 포함 SET NX로 예약한다. 거부된 요청은 만료 시간을 연장하지 않는다.
- 기록 없음, AI 실패, DB 저장 실패도 예약을 유지한다. 대기 후 재시도한다.
- 제한 초과: HTTP 429, error.code = HANDOVER_BRIEFING_RATE_LIMITED.
- 생성·질문 제한의 `Retry-After`는 Redis에 남은 시간을 초 단위로 올림한 값이다. 거절 직후 만료되면 1초를 안내한다.
- Redis 장애 또는 결과 확인 불가: HTTP 503, error.code = HANDOVER_BRIEFING_UNAVAILABLE.
- GET /babi/api/babies/{babyId}/handover-briefings/latest 는 이 제한을 적용하지 않는다.

이 정책은 MVP 기본안이다. 프로젝트별 OpenAI 사용량·비용 제한은 배포 환경에서 별도로 설정한다.
쿨다운보다 생성 시간이 길면 다음 요청과 실행이 겹칠 수 있으므로, 장시간 실행 전체를 잠그는 기능은 아니다.
