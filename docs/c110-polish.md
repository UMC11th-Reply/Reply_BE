# C110 AI 자동 변환

키보드에서 사장님이 **AI 자동 변환**을 누르면 답글창의 초안을 보낸다. 빈 답글창에서는 안내만 표시한다.

```http
POST /api/v1/generations/polish
Authorization: Bearer <accessToken>
Idempotency-Key: <UUID>
Content-Type: application/json

{"text":"맛있게 드셨다니 기뻐요 또 와줘요"}
```

| 필드 | 입력 |
| --- | --- |
| text | 사장님 초안 1~2,000자. 공백만 있거나 개인정보를 가린 뒤 비면 400 |
| review | 선택. 사용자가 붙여넣은 고객 리뷰 5~1,000자 |
| generationId | 선택. 본인의 성공한 생성 ID. ↻를 누르면 원래 초안과 직전 ID를 보내고, 리뷰가 있었다면 같은 리뷰도 보낸다. |

처음 변환할 때는 새 UUID를 발급한다. 통신 장애로 같은 요청을 재전송할 때만 키와 본문을 그대로 유지한다. 사용자가 ↻를 누르면 새 키를 발급한다. 동일한 생성 건은 추가 차감되지 않는다. 답글 원문을 저장하지 않으므로 결과 문구는 달라질 수 있다.

## 키보드 연동

- 응답의 `data`에는 `generationId`, `content`, `warnings`, `remainingCount`, `situation`, `causes`, `urgent`가 들어간다. 리뷰가 없으면 상황은 null, 원인은 빈 배열, 긴급 여부는 false다.
- 기본은 정중한 말투다. 내 말투를 선택했고 사용 가능한 예시가 있으면 말투만 참고한다. 가게 공지와 연락처를 자동으로 붙이지 않는다.
- 결과는 한 건이다. 공백을 포함해 50자 이하면 툴바에, 51자 이상이면 스크롤 가능한 큰 카드에 전문을 표시한다. 결과를 눌러야 초안을 교체한다.
- C103에서 생성한 답글을 변환할 때는 같은 고객 리뷰와 해당 생성 ID를 보낸다. 다른 리뷰나 변경한 독립 초안에 기존 ID를 보내면 409 `GENERATION_INPUT_MISMATCH`다.
- 타인·미존재 ID는 404, 처리 중은 409 `GENERATION_IN_PROGRESS`, 같은 키에 다른 본문은 409 `COMMON_DUPLICATE_REQUEST`다. 변환 중 중복 탭을 막고 실패 시 초안을 유지한다. 모델 오류나 시간 초과 시 사용량 예약은 취소된다.
