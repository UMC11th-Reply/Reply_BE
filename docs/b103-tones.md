# B103 말투 관리

마이페이지와 키보드가 같은 설정을 사용한다. 요청에는 회원 번호를 보내지 않는다. 인증된 회원의 번호로만 조회·변경한다.

| 메서드와 경로 | 입력 예시 | 성공 시 공통 응답의 `data` |
| --- | --- | --- |
| `GET /api/v1/tones/me` | 없음 | 200 · 아래 설정 객체 |
| `PATCH /api/v1/tones/me` | `{"selectedTone":"POLITE","useAcceptedReplies":false}` | 200 · 변경 후 설정 객체 |
| `POST /api/v1/tones/me/samples` | `{"content":"또 뵙겠습니다!"}` | 201 · `{"id":3,"content":"또 뵙겠습니다!"}` |
| `PATCH /api/v1/tones/me/samples/{sampleId}` | `{"content":"늘 고맙습니다!"}` | 200 · `{"id":3,"content":"늘 고맙습니다!"}` |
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
- 설정 변경 요청(`PATCH /api/v1/tones/me`)에는 한 항목 이상을 보낸다. 생략한 항목은 유지한다. 채택 답글 반영을 꺼도 기존 답글은 삭제하지 않는다.
- 직접 등록한 예시가 있거나, 채택 답글 반영이 켜져 있고 본인 가게에 채택 답글이 있으면 내 말투를 쓸 수 있다. `samples`에는 직접 등록한 예시만 최신순으로 담는다.
- 사용할 자료가 없는데 내 말투를 명시적으로 선택하면 409 `TONE_PERSONAL_UNAVAILABLE`을 반환한다. 기존 내 말투 선택이 무효가 되면 설정 조회·변경 또는 직접 예시 삭제 시 친근함으로 복귀한다. 예시 등록·삭제 후에는 설정을 다시 조회한다.
- 예시는 앞뒤 공백 제거와 NFC 정규화 후 유니코드 코드 포인트 기준 100자까지 받는다. 키보드에서 개인정보를 먼저 가리고, 서버는 전화번호·이메일·주문번호·닉네임·주소 등 인식 가능한 패턴을 추가로 제거한다. 자유 형식의 개인정보를 모두 탐지할 수는 없다.
- 빈 변경 요청, 허용되지 않는 말투, 길이 초과, 가림 후 빈 문구는 400 `COMMON_INVALID_INPUT`이다. 존재하지 않거나 타인 소유인 예시를 수정·삭제하면 동일하게 404 `TONE_SAMPLE_NOT_FOUND`를 반환한다.
- 예시 수정은 본인이 등록한 예시의 내용만 변경한다. ID, 등록 시각, 순서가 유지되며 같은 내용으로 다시 저장해도 성공한다.
- 추가·수정 시 개인정보를 제거하고 연속 공백을 하나로 정리한 결과가 본인의 다른 직접 예시와 같으면 409 `TONE_SAMPLE_DUPLICATE`를 반환한다.
- 직접 예시가 20개 이상이면 새 내용 등록은 409 `TONE_SAMPLE_LIMIT_EXCEEDED`로 거절한다. 중복 검사가 한도 검사보다 우선한다. 수정과 삭제는 가능하다. 채택 답글은 한도와 중복 검사에서 제외한다.

## 로컬 검증

Docker를 실행한 뒤 `./gradlew test --tests '*Tone*'`로 검증한다. 동시 등록 테스트는 PostgreSQL의 실제 마이그레이션을 적용한 테스트 컨테이너에서 실행된다.

[IntelliJ HTTP 요청](b103-tones.http)은 전용 로컬 DB와 8081 포트를 사용한다. 아래는 처음부터 환경을 준비할 때 쓰는 명령이다. 이미 서버와 예시 19개가 준비됐다면 바로 1~8번을 실행한다.

```sh
docker run -d --name reply-b103-local -e POSTGRES_USER=reply -e POSTGRES_PASSWORD=reply -e POSTGRES_DB=reply -p 127.0.0.1:55433:5432 postgres:17
# 기존 컨테이너가 중지된 경우 위 명령 대신 docker start reply-b103-local
DB_URL=jdbc:postgresql://127.0.0.1:55433/reply ./gradlew bootRun --args='--spring.profiles.active=local --server.address=127.0.0.1 --server.port=8081'
```

서버가 기동되면 다른 터미널에서 새 로컬 DB의 테스트 회원 1에 예시 19개를 준비한다. 이미 직접 등록한 예시가 있으면 추가하지 않는다.

```sh
docker exec -i reply-b103-local psql -U reply -d reply <<'SQL'
INSERT INTO tone_sample (member_id, content)
SELECT 1, CASE WHEN n = 0 THEN '늘 고맙습니다!'
               ELSE '다시 찾아주셔서 감사합니다! (연습 ' || lpad(n::text, 2, '0') || ')' END
FROM generate_series(0, 18) AS n
WHERE NOT EXISTS (SELECT 1 FROM tone_sample WHERE member_id = 1);
SQL
```

3·6·7번은 오류 코드까지 검사하므로 HTTP 409가 정상이다. 8번이 끝나면 2번으로 19개인지 확인한다. 4번 이후 중단했다면 같은 세션에서 8번으로 테스트 예시를 정리한 뒤 다시 시작한다.
