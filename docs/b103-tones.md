# B103 말투 관리

마이페이지와 키보드가 같은 설정을 사용한다. 요청에는 회원 번호를 보내지 않는다. 인증된 회원의 번호로만 조회·변경한다.

| 메서드와 경로 | 입력 예시 | 성공 시 공통 응답의 `data` |
| --- | --- | --- |
| `GET /api/v1/tones/me` | 없음 | 200 · 아래 설정 객체 |
| `PATCH /api/v1/tones/me` | `{"selectedTone":"POLITE","useAcceptedReplies":false}` | 200 · 변경 후 설정 객체 |
| `POST /api/v1/tones/me/samples` | `{"content":"또 뵙겠습니다!"}` | 201 · `{"id":3,"content":"또 뵙겠습니다!"}` |
| `DELETE /api/v1/tones/me/samples/{sampleId}` | 경로에 양의 정수 | 200 · `null` |

## 처음 조회할 때

```json
{
  "selectedTone": "FRIENDLY",
  "useAcceptedReplies": true,
  "personalAvailable": false,
  "samples": []
}
```

- `FRIENDLY` 친근함, `POLITE` 정중함, `SIMPLE` 담백함, `CHEERFUL` 유쾌함, `PERSONAL` 내 말투를 지원한다.
- PATCH에는 한 항목 이상을 보낸다. 생략한 항목은 유지한다. 채택 답글 반영을 꺼도 기존 답글은 삭제하지 않는다.
- 직접 등록한 예시가 있거나, 채택 답글 반영이 켜져 있고 본인 가게에 채택 답글이 있으면 내 말투를 쓸 수 있다. `samples`에는 직접 등록한 예시만 최신순으로 담는다.
- 사용할 자료가 없는데 내 말투를 명시적으로 선택하면 409 `TONE_PERSONAL_UNAVAILABLE`을 반환한다. 기존 내 말투 선택이 무효가 되면 설정 조회·변경 또는 직접 예시 삭제 시 친근함으로 복귀한다. 예시 등록·삭제 후에는 설정을 다시 조회한다.
- 예시는 앞뒤 공백 제거와 NFC 정규화 후 유니코드 코드 포인트 기준 100자까지 받는다. 키보드에서 개인정보를 먼저 가리고, 서버는 전화번호·이메일·주문번호·닉네임·주소 등 인식 가능한 패턴을 추가로 제거한다. 자유 형식의 개인정보를 모두 탐지할 수는 없다.
- 빈 변경 요청, 허용되지 않는 말투, 길이 초과, 가림 후 빈 문구는 400 `COMMON_INVALID_INPUT`이다. 존재하지 않거나 타인 소유인 예시를 삭제하면 동일하게 404 `TONE_SAMPLE_NOT_FOUND`를 반환한다.

## 연동 전 확인

1. 인증 PR #25 적용 후 인증 주체의 이름에 회원 번호가 들어오는지 확인한다. 개발 토큰으로 테스트할 때도 해당 `member.id`가 DB에 있어야 한다.
2. 공용 스키마에서 `tone_profile.member_id`의 유일성, `tone_sample`의 자동 생성 ID와 등록 시각, `reply.store_id → store.member_id`를 통한 채택 기록 조회를 확인한다. 채택 답글 반영의 초기값은 ERD 초안의 `true`를 따른다.
3. Docker가 실행 중인 환경에서 `./gradlew test --tests '*ToneIntegrationTest'`로 PostgreSQL 17에서 검증한다. `src/test/resources/tone-fixture.sql`은 각 테스트의 트랜잭션 안에서만 쓰는 임시 테이블이다. 서비스 DB에는 공용 마이그레이션을 적용해야 한다.
