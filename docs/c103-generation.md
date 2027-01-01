# C103 답글 생성과 재생성

두 요청은 로그인한 회원의 토큰을 사용한다. 고객이 작성한 글은 리뷰, 사장님이 고객에게 남길 글은 답글이다.

| 키보드 동작 | 요청 | 요청 본문 |
| --- | --- | --- |
| 리뷰를 붙여넣고 말투 선택 | `POST /api/v1/generations` | `{"review":"포장이 꼼꼼해서 좋았어요.","rating":5,"tone":"FRIENDLY"}` |
| 다시 만들기에서 말투 변경 | `POST /api/v1/generations/{generationId}/regenerate` | 원래 리뷰와 변경한 말투, 선택 별점 |
| 상황이 달라요 | 같은 재생성 경로 | `{"review":"포장이 꼼꼼해서 좋았어요.","tone":"POLITE","situation":"PRAISE","causes":["PACKAGING"]}` |

- 처음 생성할 때는 `Idempotency-Key` 헤더에 UUID를 보낸다. 통신 오류로 재전송하는 경우에만 같은 키와 본문을 사용한다. 재생성은 처음 받은 ID를 경로에 넣고 같은 리뷰를 보낸다.
- 리뷰는 5~1,000자, 별점은 생략하거나 1~5 사이 정수다. 말투는 친근함, 정중함, 담백함, 유쾌함, 내 말투 순으로 `FRIENDLY`, `POLITE`, `SIMPLE`, `CHEERFUL`, `PERSONAL`이다. 내 말투를 사용할 수 없을 때는 409 `TONE_PERSONAL_UNAVAILABLE`을 반환한다.
- 자동 재분류는 `situation`과 `causes`를 모두 생략한다. 수동 변경은 두 값을 함께 보내며 원인은 중복 없이 0~2개다. 원인이 없으면 빈 배열을 보낸다.
- 응답의 `data`에는 `generationId`, `situation`, `situationUncertain`, `causes`, `urgent`, `urgentReasons`, `candidates`, `remainingCount`가 들어간다. 칭찬·요구는 한 장이며 전략은 null이다. 부분 불만·심각한 불만·악성은 개선 약속, 상황 설명, 연락 안내 순으로 세 장이다. 긴급 상황이면 연락 안내가 먼저 온다.
- 각 후보의 `content`는 공지까지 포함한 최종 문구다. `noticeIncluded`로 공지 포함 여부를 표시한다. `warnings`는 후보별 주의사항이다. 키보드에서 고객 정보를 먼저 제거하고 서버에서 알려진 패턴을 추가로 가린다.

## 사용량과 실패 처리

- 사용량 서비스가 월별로 동일 리뷰 차감을 관리한다. 앞뒤 공백을 제거하고 NFC로 정규화한 리뷰의 해시를 비교하며, 다른 리뷰는 가림 결과가 같아도 기존 ID로 재생성할 수 없다. 재생성은 기존 생성 ID와 차감을 유지한다. 응답 본문은 저장하지 않으므로 같은 요청을 재전송해도 모델이 만든 문구는 달라질 수 있다.
- 입력 오류는 400, 링크·숫자뿐인 입력은 422다. 본인의 성공한 생성 기록이 없으면 404, 다른 리뷰는 409 `GENERATION_INPUT_MISMATCH`, 요청 처리 중은 409 `GENERATION_IN_PROGRESS`, 같은 키에 다른 본문은 409 `COMMON_DUPLICATE_REQUEST`다.
- 외부 호출은 최대 8초다. 실패하거나 처리 시간이 키보드의 10초 제한을 넘으면 예약을 취소한다. 중단된 요청은 1분 뒤부터 30초 주기로 복구한다. 모델 응답 오류는 502, 설정 누락은 503, 시간 초과는 504다.

## 실행 조건

- 사용량 서비스 [#35](https://github.com/UMC11th-Reply/Reply_BE/pull/35)를 포함한다. PostgreSQL 마이그레이션이 필요하다. Docker를 실행한 뒤 `./gradlew test --tests '*GenerationApiTest'`로 외부 호출 없이 검증한다.
- 실제 호출 시에는 서버 실행 환경에서만 `ANTHROPIC_API_KEY`를 지정한다. 공유 개발 토큰으로 접근할 수 있는 환경에 과금 키를 넣지 않는다. 재생성도 외부 모델 비용은 발생할 수 있다.
