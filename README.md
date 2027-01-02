# Reply BE

Reply 백엔드 서버입니다. `main`은 기준 브랜치, `dev`는 작업을 모으는 GitHub 기본 브랜치입니다.

## 기술 스택

| 구분 | 사용 기술 |
| --- | --- |
| 언어·프레임워크 | Java 21, Spring Boot 4.2 |
| DB | PostgreSQL 17, Spring Data JPA, Flyway |
| 인증·검증 | Spring Security, Bean Validation |
| API 문서 | springdoc-openapi (Swagger UI) |
| 테스트·포맷 | JUnit 5, Testcontainers, Spotless |

## 실행

JDK 21과 Docker Desktop을 준비합니다. 주 버전은 `.java-version`, Gradle 도구 체인, CI에서 21로 맞춥니다.
IntelliJ에서는 Project SDK와 Gradle JVM을 모두 JDK 21로 설정하고 Gradle Wrapper를 사용합니다.
터미널에서는 `./gradlew --version`으로 JVM을 확인합니다.

```sh
docker compose up -d     # 로컬 DB 실행
./gradlew bootRun        # 서버 실행 (Windows: .\gradlew.bat bootRun)
```

- 상태 확인: http://localhost:8080/actuator/health
- API 문서: http://localhost:8080/swagger-ui.html

Swagger UI에서 태그를 검색할 수 있습니다. **Authorize**에서 Bearer 접두어 없이 토큰 값만 입력합니다.
운영 환경에서는 문서를 비활성화합니다.

### 개발용 토큰

소셜 로그인 없이 API를 테스트할 때 씁니다. `local`, `dev`에서만 동작하고 `prod`에는 없습니다.

1. Swagger UI의 **개발용**에서 `POST /api/v1/dev/token`에 `{ "memberId": 1 }`을 보냅니다. `dev` 서버에서는 `{ "memberId": 1, "password": "팀 비밀번호" }`를 보냅니다.
2. 응답의 `accessToken`을 **Authorize**에 넣고 API를 실행합니다. 1시간 동안 쓸 수 있고, 로컬 서버를 다시 켜면 새로 받아야 합니다.

Controller에서는 `@LoginMemberId long memberId`로 로그인한 회원 번호를 받습니다. 토큰은 회원이 DB에 있는지 확인하지 않고 만듭니다.
`dev` 서버에는 환경변수 `DEV_TOKEN_PASSWORD`를 16자 이상의 임의 값으로 넣습니다. 비어 있으면 토큰을 받을 수 없습니다(403). 팀원은 비밀번호만 알면 어떤 회원 번호로도 토큰을 받을 수 있으므로 가짜 데이터만 넣습니다.

### 환경변수

기본 프로필은 `local`이고 `compose.yaml`의 DB에 연결합니다. `dev`, `prod`는 `SPRING_PROFILES_ACTIVE`로 선택하고 아래 환경변수를 주입합니다.

| 환경변수 | 설명 |
| --- | --- |
| `DB_URL` | 예: `jdbc:postgresql://호스트:5432/reply` |
| `DB_USERNAME` | DB 사용자 |
| `DB_PASSWORD` | DB 비밀번호 |
| `STORAGE_BUCKET` | 문의·프로필 사진을 올리는 S3 버킷. 비어 있으면 사진 기능만 실패합니다 |
| `STORAGE_REGION` | 버킷의 리전. 기본값 `ap-northeast-2` |
| `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | 버킷 접근 키. 서버에 IAM 역할을 붙이면 넣지 않습니다. 키나 역할에 `s3:PutObject`, `s3:GetObject`, `s3:DeleteObject`, `s3:ListBucket` 권한이 필요합니다 |
| `FCM_CREDENTIALS` | 푸시를 보내는 Firebase 서비스 계정 키(JSON). 파일이면 `file:/경로/키.json`, 값으로 넣으면 `base64:인코딩한 값`으로 적습니다. 비어 있으면 푸시를 보내지 않습니다 |
| `JWT_SECRET` | accessToken 서명 키. 32바이트 이상의 임의 값이며 서버마다 다르게 만듭니다 |
| `ADMIN_INITIAL_LOGIN_ID` | 초기 관리자 아이디. 관리자 계정이 없는 DB에서만 사용합니다 |
| `ADMIN_INITIAL_PASSWORD` | 초기 관리자 임시 비밀번호. 초기 계정을 만들 때 두 값을 함께 설정합니다 |
| `ADMOB_AD_UNIT_IDS` | 보상형 광고 단위 번호(`ca-app-pub-…/` 뒤의 숫자). 쉼표로 여러 개. 비어 있으면 광고 보상을 주지 않습니다 |
| `KAKAO_CLIENT_ID` | 카카오 네이티브 앱 키. 비어 있으면 카카오 로그인은 503으로 응답합니다 |
| `KAKAO_ADMIN_KEY` | 카카오 어드민 키. 비어 있으면 탈퇴할 때 카카오 연결을 끊지 않습니다 |
| `APPLE_CLIENT_ID` | iOS 앱의 번들 ID. 비어 있으면 Apple 로그인은 503으로 응답합니다 |

로컬 기본값은 별도 파일 없이 사용할 수 있습니다. 값을 바꿀 때만 루트의 `.env.example`을 `.env`로 복사하고
IntelliJ 실행 구성의 환경변수 파일로 지정합니다. Gradle은 `.env`를 자동으로 읽지 않습니다.
macOS 터미널에서는 직접 작성하고 신뢰하는 파일만 다음과 같이 불러옵니다.

```sh
cp -n .env.example .env
# 필요한 값을 수정한 뒤 실행
(set -a && . ./.env && ./gradlew bootRun)
```

`DB_*`는 서버의 접속 설정입니다. 변경해도 Compose의 PostgreSQL 계정은 바뀌지 않습니다.
비밀값, `.env`, Apple 키 파일은 커밋하지 않습니다.

### 관리자 화면

서버 실행 후 `/admin/`에서 문의 답변을 등록하고 서비스 공지를 올릴 수 있습니다.

- `local`, `dev`, `prod` 모두 초기 관리자 설정을 실행 환경에서 읽습니다. 아이디는 50자까지, 비밀번호는 8자 이상이고 UTF-8 기준 72바이트 이하여야 합니다.
- 서버 시작 시 관리자 계정이 하나도 없으면 설정값으로 임시 계정을 만듭니다. 이미 관리자가 있으면 설정값을 바꿔도 계정을 수정하거나 추가하지 않습니다. 두 설정을 비워 두면 초기 계정 생성을 건너뜁니다.
- 처음 로그인하면 비밀번호 변경 화면이 열립니다. 변경 후에는 새 비밀번호로 다시 로그인합니다. 첫 계정 생성이 끝나면 다음 실행부터 초기 비밀번호 설정을 빼도 됩니다.
- 같은 IP에서 아이디와 관계없이 5번 연속 로그인에 실패하면 10분 동안 막습니다. 서버를 재시작하면 초기화됩니다.
- 운영 환경에서는 HTTPS로 접속해야 로그인이 유지됩니다.
- 문의 답변은 작성자의 앱 알림 목록에, 서비스 공지는 등록 시점에 가입 중인 전체 회원의 앱 알림 목록에 표시됩니다.

### 포맷과 검사

편집기의 EditorConfig 지원을 켜면 `.editorconfig`의 들여쓰기와 줄바꿈을 적용합니다.
Java 포맷은 Spotless의 Google Java Format(AOSP)을 기준으로 합니다.
IntelliJ에서 저장 시 자동 정렬하려면 google-java-format 플러그인을 AOSP로 설정하고
Actions on Save에서 Reformat code를 켭니다. PR 전에는 아래 명령으로 확인합니다.

```sh
./gradlew spotlessApply  # 포맷 자동 정리
./gradlew build          # 포맷 검사, 빌드, 테스트 (Docker 실행 필요)
```

## 폴더 구조

도메인별 계층형 구조이며 서버는 하나로 배포합니다.

```
src/main/java/com/umc/reply/
├── domain/
│   └── <도메인>/
│       ├── controller/       # API, docs/에는 Swagger 설명
│       ├── dto/              # request, response
│       ├── entity/
│       ├── enums/
│       ├── exception/        # 도메인별 ErrorCode
│       ├── repository/
│       └── service/          # command(저장·수정·삭제), query(조회)
└── global/
    ├── config/
    ├── security/
    ├── swagger/
    ├── response/             # 공통 응답
    ├── exception/            # 공통 오류 처리
    └── external/             # LLM·소셜 로그인·광고 연결(adapter)
```

`generation`에는 프롬프트를 두는 `prompt/`와 LLM 호출 인터페이스를 두는 `port/`가 더 있습니다.

- 다른 도메인의 데이터는 상대 Repository가 아니라 Service를 통해 사용합니다.
- LLM 등 외부 API는 DB 트랜잭션 밖에서 호출합니다.
- Entity를 그대로 응답하지 않고 Response DTO로 바꿉니다.
- 리뷰 원문, 답글, 토큰은 로그에 남기지 않습니다.

### DB 변경

테이블은 `src/main/resources/db/migration`의 Flyway 파일로만 변경합니다. 이미 공유한 파일은 수정하지 않고 `V20261230_2350__create_tables.sql`처럼 날짜와 시간을 붙인 새 파일을 추가합니다.

`local`, `dev`에서는 `db/testdata`도 실행해 1번 회원과 빈 가게를 넣습니다. `prod`에는 들어가지 않습니다.

### 개발 서버 배포

`dev`에 머지되면 `Deploy dev` 워크플로가 빌드와 테스트를 거쳐 개발 서버(https://api-dev.repl.ai.kr)에 자동으로 올립니다. 새 버전이 켜지지 않으면 이전 버전으로 되돌리고 실패로 표시합니다. 다시 배포하려면 Actions의 `Deploy dev`에서 `dev`를 골라 실행합니다.

- DB 변경 파일의 날짜가 이미 배포된 파일보다 앞서면 서버가 켜지지 않습니다. 머지하기 전에 `dev`의 마지막 파일보다 뒤인지 확인합니다.
- 새 환경변수는 머지하기 전에 손성원에게 알려 서버에 먼저 넣습니다. 값은 PR과 코드에 적지 않습니다.

### 공통 응답

```json
{ "success": true, "code": "SUCCESS", "message": "요청에 성공했습니다.", "data": {} }
```

실패하면 `success`가 `false`이고 `code`에 ErrorCode가 들어갑니다. 앱은 `message`가 아니라 `code`로 상황을 구분합니다.

## 담당자

| 담당자 | 기능 | 도메인 | 공통 담당 |
| --- | --- | --- | --- |
| 손성원 | 로그인·약관·설정·탈퇴 | `auth`, `member` | 인증 지원, Apple·카카오 |
| 박시현 | 답글 기록 저장 | `reply` (저장) | Apple 서명 |
| 김채연 | AI 답글·말투·안전 | `generation` | 서버 구조, API 명세, 서버 CI, LLM |
| 김상우 | 가게·사용량·광고 | `store`, `usage` | DB 구조·ERD·마이그레이션, 배포 |
| 이승준 | 기록 조회·리포트·알림·의견 | `reply` (조회·삭제), `report`, `notification`, `feedback` | 교차 QA 취합 |

## 협업 규칙

1. **Feature · Bug · Refactor · Task · Document** 양식 중 하나로 이슈를 만듭니다. 담당 파트는 `BE` 또는 `AI`를 선택합니다.
2. 이슈를 먼저 만든 뒤 `dev`에서 `<유형>/<이슈번호>-<기능ID>-<작업명>` 형식으로 브랜치를 만듭니다. 예: `feat/12-C103-reply-tone`. 이슈 양식에 기능 ID 칸이 없는 작업은 `공통`을 쓰고, 번호나 기능 ID가 이슈와 다르면 `issue-link` 검사에서 막힙니다. 유형은 `feat`, `fix`, `docs`, `chore`, `refactor`를 사용합니다. PR 제목은 `[Feature]`, `[Bug]`, `[Refactor]`, `[Task]`, `[Document]` 중 하나로 시작합니다.
3. `dev`로 PR을 올리고 템플릿의 모든 항목을 작성합니다. 관련 이슈에는 `Closes #12`를 한 줄로 적고, 머지 뒤에도 QA가 남으면 `Refs #12`를 씁니다.
4. 관련 기능 팀원 1명의 승인, CI 통과, CodeRabbit 리뷰를 확인하고 머지합니다. **작업 도메인**은 이슈 양식에서 고르거나 PR 템플릿에서 체크하면 같은 이름의 라벨이 자동으로 붙습니다.

### 커밋 메시지

`<type>(<scope>): <변경 요약>` 형식을 사용합니다. `scope`는 `be`, `ai`이며 범위를 표시할 때만 붙입니다.

| `type` | 사용 시점 |
| --- | --- |
| `feat`, `fix` | 기능 추가, 버그 수정 |
| `refactor`, `style` | 동작 유지 구조 변경, 포맷 정리 |
| `docs`, `test` | 문서, 테스트 변경 |
| `build`, `ci`, `chore` | 빌드·의존성, 자동 검사, 기타 유지보수 |

예시: `feat(be): 답글 기록 API 추가`, `fix(ai): 답글 생성 실패 응답 처리`

### 이슈 상태와 Notion 작업 티켓 관리

열린 이슈에는 `status:todo` → `status:in-progress` → `status:review` 라벨 중 하나를 붙입니다. 동기화 워크플로가 Notion `작업 티켓 관리`에서 `[Reply_BE#12]`로 시작하는 카드의 상태를 `시작 전`, `진행 중`으로 갱신하고, 이슈를 닫으면 `완료`로 바꿉니다. 작성자, 담당자(GitHub 아이디), 유형(작업 유형)도 함께 채웁니다. 작업 일정(생성일~닫은 날), 관련 마일스톤(개발 단계), 원본 이슈도 자동으로 연결합니다. 상태는 GitHub 이슈에서 변경하고 카드 제목의 접두어는 수정하지 않습니다.

연결하려면 `작업 티켓 관리` 조회·추가·수정 권한이 있는 Notion 토큰을 Actions Secret `NOTION_TOKEN`으로 등록해야 합니다.
