-- 로그인·회원·약관
CREATE TABLE member (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  credit_alert boolean NOT NULL DEFAULT true,
  service_alert boolean NOT NULL DEFAULT false,
  report_alert boolean NOT NULL DEFAULT true,
  all_alert boolean NOT NULL DEFAULT true,
  profile_image_key varchar(255),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE social_account (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  provider varchar(10) NOT NULL CHECK (provider IN ('APPLE','KAKAO')),
  provider_user_id varchar(255) NOT NULL,
  provider_refresh_token_enc text,
  UNIQUE (provider, provider_user_id)
);
CREATE INDEX idx_social_account_member ON social_account (member_id);
CREATE TABLE refresh_token (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  token_hash varchar(64) NOT NULL UNIQUE,
  expires_at timestamptz NOT NULL
);
CREATE INDEX idx_refresh_token_member ON refresh_token (member_id);
CREATE TABLE terms (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  type varchar(20) NOT NULL CHECK (type IN ('SERVICE','PRIVACY','MARKETING','NIGHT_MARKETING')),
  version varchar(20) NOT NULL,
  required boolean NOT NULL,
  content_url varchar(500) NOT NULL,
  effective_at timestamptz NOT NULL,
  UNIQUE (type, version)
);
CREATE TABLE member_terms_agreement (
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  terms_id bigint NOT NULL REFERENCES terms(id),
  agreed boolean NOT NULL,
  agreed_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (member_id, terms_id)
);
CREATE TABLE withdrawn_member (
  identity_hash varchar(64) PRIMARY KEY,
  used_count int NOT NULL CHECK (used_count >= 0),
  ad_count int NOT NULL CHECK (ad_count >= 0),
  withdrawn_at timestamptz NOT NULL DEFAULT now()
);
-- 관리자 화면 로그인용. 계정은 이 파일에 넣지 않고 서버에서 등록한다
CREATE TABLE admin_account (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  login_id varchar(50) NOT NULL UNIQUE,
  password_hash varchar(255) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

-- 가게
CREATE TABLE store (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL UNIQUE REFERENCES member(id) ON DELETE CASCADE,
  name varchar(20) CHECK (btrim(name) <> ''),
  category varchar(20) CHECK (category IN ('RESTAURANT','CAFE','PUB','HAIR','BEAUTY','FITNESS',
    'LODGING','EDUCATION','PET','SHOPPING','LIVING','ETC')),
  contact varchar(14) CHECK (contact ~ '^[0-9-]+$'),
  reward_policy varchar(50),
  notice_enabled boolean NOT NULL DEFAULT true,
  notice_updated_at timestamptz,
  updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((name IS NULL) = (category IS NULL))
);
CREATE TABLE store_review_app (
  store_id bigint NOT NULL REFERENCES store(id) ON DELETE CASCADE,
  app varchar(20) NOT NULL CHECK (app IN ('NAVER_PLACE','KAKAO_MAP','GOOGLE_MAPS','BAEMIN',
    'COUPANG_EATS','YOGIYO','DDANGYO','YANOLJA','YEOGI','SMART_STORE','ETC')),
  PRIMARY KEY (store_id, app)
);
CREATE TABLE store_menu (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES store(id) ON DELETE CASCADE,
  name varchar(20) NOT NULL,
  sort_order int NOT NULL,
  UNIQUE (store_id, name)
);
CREATE TABLE store_banned_word (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES store(id) ON DELETE CASCADE,
  word varchar(15) NOT NULL,
  UNIQUE (store_id, word)
);
CREATE TABLE store_notice (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES store(id) ON DELETE CASCADE,
  content varchar(40) NOT NULL,
  insertion varchar(20) NOT NULL CHECK (insertion IN ('WHEN_RELATED','EVERY_REPLY')),
  pinned boolean NOT NULL DEFAULT false,
  start_date date,
  end_date date,
  sort_order int NOT NULL,
  CHECK (pinned = (start_date IS NULL) AND pinned = (end_date IS NULL)),
  CHECK (end_date >= start_date)
);
CREATE INDEX idx_store_notice_store ON store_notice (store_id, sort_order);

-- 말투·생성
CREATE TABLE tone_profile (
  member_id bigint PRIMARY KEY REFERENCES member(id) ON DELETE CASCADE,
  selected_tone varchar(20) NOT NULL DEFAULT 'FRIENDLY'
    CHECK (selected_tone IN ('FRIENDLY','POLITE','SIMPLE','CHEERFUL','PERSONAL')),
  use_accepted_replies boolean NOT NULL DEFAULT true
);
CREATE TABLE tone_sample (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  content varchar(100) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_tone_sample_member ON tone_sample (member_id);
CREATE TABLE generation (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  request_key uuid NOT NULL,
  type varchar(10) NOT NULL CHECK (type IN ('REVIEW','POLISH')),
  status varchar(10) NOT NULL CHECK (status IN ('REQUESTED','SUCCEEDED','FAILED')),
  input_hash varchar(64) NOT NULL,
  error_code varchar(50),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (member_id, request_key)
);

-- 사용량·광고
CREATE TABLE monthly_usage (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  year_month varchar(7) NOT NULL CHECK (year_month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
  base_count int NOT NULL DEFAULT 30 CHECK (base_count >= 0),
  ad_count int NOT NULL DEFAULT 0 CHECK (ad_count >= 0),
  used_count int NOT NULL DEFAULT 0,
  UNIQUE (member_id, year_month),
  CHECK (used_count BETWEEN 0 AND base_count + ad_count)
);
-- 관리자 화면의 '오늘 생성된 답글'. 탈퇴해도 줄지 않게 날짜별 합계만 저장 (G104)
CREATE TABLE daily_reply_count (
  reply_date date PRIMARY KEY,
  reply_count int NOT NULL DEFAULT 0 CHECK (reply_count >= 0)
);
CREATE TABLE usage_history (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  monthly_usage_id bigint NOT NULL REFERENCES monthly_usage(id) ON DELETE CASCADE,
  generation_id bigint NOT NULL UNIQUE REFERENCES generation(id) ON DELETE CASCADE,
  status varchar(10) NOT NULL CHECK (status IN ('RESERVED','CONFIRMED','CANCELED')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_usage_history_month ON usage_history (monthly_usage_id);
CREATE TABLE ad_reward (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  monthly_usage_id bigint NOT NULL REFERENCES monthly_usage(id) ON DELETE CASCADE,
  transaction_id varchar(255) NOT NULL UNIQUE,
  amount int NOT NULL DEFAULT 5 CHECK (amount > 0),
  rewarded_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_ad_reward_month ON ad_reward (monthly_usage_id);

-- 답글 기록
CREATE TABLE reply (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES store(id) ON DELETE CASCADE,
  generation_id bigint REFERENCES generation(id) ON DELETE SET NULL,
  request_key uuid NOT NULL,
  review text CHECK (char_length(review) <= 1000),
  content text NOT NULL CHECK (content ~ '\S'),
  rating smallint CHECK (rating BETWEEN 1 AND 5),
  situation varchar(20) CHECK (situation IN ('PRAISE','COMPLAINT','SEVERE','REQUEST','MALICIOUS')),
  urgent boolean NOT NULL DEFAULT false,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (store_id, request_key)
);
CREATE INDEX idx_reply_store_created ON reply (store_id, created_at DESC, id DESC);
CREATE INDEX idx_reply_generation ON reply (generation_id);
CREATE TABLE reply_cause (
  reply_id bigint NOT NULL REFERENCES reply(id) ON DELETE CASCADE,
  cause varchar(20) NOT NULL CHECK (cause IN ('TASTE','QUANTITY','PACKAGING','DELIVERY','DELAY',
    'MISSING','HYGIENE','PRICE','SERVICE')),
  PRIMARY KEY (reply_id, cause)
);

-- 리포트·알림·문의
CREATE TABLE reply_insight (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  reply_id bigint NOT NULL REFERENCES reply(id) ON DELETE CASCADE,
  type varchar(10) NOT NULL CHECK (type IN ('MENU','REQUEST')),
  label varchar(50) NOT NULL,
  sentiment varchar(10) CHECK (sentiment IN ('GOOD','BAD')),
  CHECK ((type = 'MENU') = (sentiment IS NOT NULL)),
  UNIQUE NULLS NOT DISTINCT (reply_id, type, label, sentiment)
);
CREATE TABLE monthly_report (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  store_id bigint NOT NULL REFERENCES store(id) ON DELETE CASCADE,
  year_month varchar(7) NOT NULL CHECK (year_month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
  summary text,
  improvement jsonb,
  needs_refresh boolean NOT NULL DEFAULT false,
  published_at timestamptz,
  read_at timestamptz,
  UNIQUE (store_id, year_month)
);
CREATE TABLE notification (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  type varchar(20) NOT NULL CHECK (type IN ('MONTHLY_REPORT','AD_REWARD','MONTHLY_REFILL',
    'CREDIT_LOW','CREDIT_EXHAUSTED','NOTICE_EXPIRED','SERVICE_NOTICE','FEEDBACK_ANSWER')),
  title varchar(100) NOT NULL,
  description varchar(255),
  target jsonb,
  dedup_key varchar(100) NOT NULL,
  occurred_at timestamptz NOT NULL DEFAULT now(),
  read_at timestamptz
);
-- 알림은 같은 종류여도 쌓고, 같은 이벤트만 한 번 (D108)
CREATE UNIQUE INDEX uq_notification_event ON notification (member_id, dedup_key);
CREATE INDEX idx_notification_member ON notification (member_id, occurred_at DESC, id DESC);
CREATE TABLE device_token (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  token text NOT NULL UNIQUE,
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_device_token_member ON device_token (member_id);
CREATE TABLE feedback (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
  request_key uuid NOT NULL,
  type varchar(20) NOT NULL CHECK (type IN ('INQUIRY','BUG','SUGGESTION','AWKWARD','PRAISE')),
  title varchar(40) CHECK (title ~ '\S'),
  content varchar(2000) CHECK (content ~ '\S'),
  reproduction varchar(10) CHECK (reproduction IN ('YES','NO','UNKNOWN')),
  reason varchar(20) CHECK (reason IN ('STIFF','INCORRECT','LONG','MISSING_STORE','OTHER')),
  app_version varchar(20),
  device varchar(100),
  status varchar(10) NOT NULL DEFAULT 'RECEIVED' CHECK (status IN ('RECEIVED','ANSWERED','APPLIED')),
  answer text,
  answered_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (member_id, request_key),
  CHECK (type = 'AWKWARD' OR (title IS NOT NULL AND content IS NOT NULL)),
  CHECK ((type = 'AWKWARD') = (reason IS NOT NULL)),
  CHECK ((type = 'BUG') = (reproduction IS NOT NULL)),
  CHECK ((answer IS NULL) = (answered_at IS NULL))
);
CREATE INDEX idx_feedback_member ON feedback (member_id, created_at DESC, id DESC);
CREATE TABLE feedback_image (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  feedback_id bigint NOT NULL REFERENCES feedback(id) ON DELETE CASCADE,
  position smallint NOT NULL CHECK (position BETWEEN 1 AND 3),
  object_key varchar(255) NOT NULL UNIQUE,
  UNIQUE (feedback_id, position)
);

-- 한글 이름 (논리 ERD용)
COMMENT ON TABLE member IS '회원';
COMMENT ON COLUMN member.id IS '번호';
COMMENT ON COLUMN member.credit_alert IS '크레딧 알림';
COMMENT ON COLUMN member.service_alert IS '서비스 공지 알림';
COMMENT ON COLUMN member.report_alert IS '월간 리포트 알림';
COMMENT ON COLUMN member.all_alert IS '전체 알림';
COMMENT ON COLUMN member.profile_image_key IS '프로필 사진';
COMMENT ON COLUMN member.created_at IS '가입 시각';
COMMENT ON TABLE social_account IS '소셜 계정';
COMMENT ON COLUMN social_account.id IS '번호';
COMMENT ON COLUMN social_account.member_id IS '회원';
COMMENT ON COLUMN social_account.provider IS '로그인 수단';
COMMENT ON COLUMN social_account.provider_user_id IS '소셜 회원 번호';
COMMENT ON COLUMN social_account.provider_refresh_token_enc IS '연결 해제용 토큰';
COMMENT ON TABLE refresh_token IS '재발급 토큰';
COMMENT ON COLUMN refresh_token.id IS '번호';
COMMENT ON COLUMN refresh_token.member_id IS '회원';
COMMENT ON COLUMN refresh_token.token_hash IS '토큰 해시';
COMMENT ON COLUMN refresh_token.expires_at IS '만료 시각';
COMMENT ON TABLE terms IS '약관';
COMMENT ON COLUMN terms.id IS '번호';
COMMENT ON COLUMN terms.type IS '약관 종류';
COMMENT ON COLUMN terms.version IS '버전';
COMMENT ON COLUMN terms.required IS '필수 여부';
COMMENT ON COLUMN terms.content_url IS '약관 주소';
COMMENT ON COLUMN terms.effective_at IS '시행 시각';
COMMENT ON TABLE member_terms_agreement IS '약관 동의';
COMMENT ON COLUMN member_terms_agreement.member_id IS '회원';
COMMENT ON COLUMN member_terms_agreement.terms_id IS '약관';
COMMENT ON COLUMN member_terms_agreement.agreed IS '동의 여부';
COMMENT ON COLUMN member_terms_agreement.agreed_at IS '동의·철회 시각';
COMMENT ON TABLE withdrawn_member IS '탈퇴 기록';
COMMENT ON COLUMN withdrawn_member.identity_hash IS '소셜 계정 해시';
COMMENT ON COLUMN withdrawn_member.used_count IS '탈퇴한 달에 쓴 횟수';
COMMENT ON COLUMN withdrawn_member.ad_count IS '탈퇴한 달에 광고로 받은 횟수';
COMMENT ON COLUMN withdrawn_member.withdrawn_at IS '탈퇴 시각';
COMMENT ON TABLE admin_account IS '관리자 계정';
COMMENT ON COLUMN admin_account.id IS '번호';
COMMENT ON COLUMN admin_account.login_id IS '아이디';
COMMENT ON COLUMN admin_account.password_hash IS '비밀번호 해시';
COMMENT ON COLUMN admin_account.created_at IS '등록 시각';
COMMENT ON TABLE store IS '가게';
COMMENT ON COLUMN store.id IS '번호';
COMMENT ON COLUMN store.member_id IS '회원';
COMMENT ON COLUMN store.name IS '가게 이름';
COMMENT ON COLUMN store.category IS '업종';
COMMENT ON COLUMN store.contact IS '연락처';
COMMENT ON COLUMN store.reward_policy IS '보상 정책';
COMMENT ON COLUMN store.notice_enabled IS '답글에 공지 넣기';
COMMENT ON COLUMN store.notice_updated_at IS '공지 마지막 수정 시각';
COMMENT ON COLUMN store.updated_at IS '수정 시각';
COMMENT ON TABLE store_review_app IS '리뷰 받는 앱';
COMMENT ON COLUMN store_review_app.store_id IS '가게';
COMMENT ON COLUMN store_review_app.app IS '앱';
COMMENT ON TABLE store_menu IS '메뉴';
COMMENT ON COLUMN store_menu.id IS '번호';
COMMENT ON COLUMN store_menu.store_id IS '가게';
COMMENT ON COLUMN store_menu.name IS '이름';
COMMENT ON COLUMN store_menu.sort_order IS '순서';
COMMENT ON TABLE store_banned_word IS '금지어';
COMMENT ON COLUMN store_banned_word.id IS '번호';
COMMENT ON COLUMN store_banned_word.store_id IS '가게';
COMMENT ON COLUMN store_banned_word.word IS '금지어';
COMMENT ON TABLE store_notice IS '가게 공지';
COMMENT ON COLUMN store_notice.id IS '번호';
COMMENT ON COLUMN store_notice.store_id IS '가게';
COMMENT ON COLUMN store_notice.content IS '문구';
COMMENT ON COLUMN store_notice.insertion IS '답글에 넣는 방식';
COMMENT ON COLUMN store_notice.pinned IS '맨 위 고정';
COMMENT ON COLUMN store_notice.start_date IS '시작하는 날';
COMMENT ON COLUMN store_notice.end_date IS '끝나는 날';
COMMENT ON COLUMN store_notice.sort_order IS '순서';
COMMENT ON TABLE tone_profile IS '말투 설정';
COMMENT ON COLUMN tone_profile.member_id IS '회원';
COMMENT ON COLUMN tone_profile.selected_tone IS '기본 말투';
COMMENT ON COLUMN tone_profile.use_accepted_replies IS '채택한 답글 반영하기';
COMMENT ON TABLE tone_sample IS '말투 답글';
COMMENT ON COLUMN tone_sample.id IS '번호';
COMMENT ON COLUMN tone_sample.member_id IS '회원';
COMMENT ON COLUMN tone_sample.content IS '답글';
COMMENT ON COLUMN tone_sample.created_at IS '추가한 시각';
COMMENT ON TABLE generation IS '생성 요청';
COMMENT ON COLUMN generation.id IS '번호';
COMMENT ON COLUMN generation.member_id IS '회원';
COMMENT ON COLUMN generation.request_key IS '중복 방지 키';
COMMENT ON COLUMN generation.type IS '생성 종류';
COMMENT ON COLUMN generation.status IS '상태';
COMMENT ON COLUMN generation.input_hash IS '입력 글 해시';
COMMENT ON COLUMN generation.error_code IS '오류 코드';
COMMENT ON COLUMN generation.created_at IS '처음 요청 시각';
COMMENT ON COLUMN generation.updated_at IS '상태 변경 시각';
COMMENT ON TABLE monthly_usage IS '월별 횟수';
COMMENT ON COLUMN monthly_usage.id IS '번호';
COMMENT ON COLUMN monthly_usage.member_id IS '회원';
COMMENT ON COLUMN monthly_usage.year_month IS '기준 월';
COMMENT ON COLUMN monthly_usage.base_count IS '기본 횟수';
COMMENT ON COLUMN monthly_usage.ad_count IS '광고로 받은 횟수';
COMMENT ON COLUMN monthly_usage.used_count IS '사용한 횟수';
COMMENT ON TABLE daily_reply_count IS '날짜별 답글 수';
COMMENT ON COLUMN daily_reply_count.reply_date IS '날짜';
COMMENT ON COLUMN daily_reply_count.reply_count IS '답글 수';
COMMENT ON TABLE usage_history IS '차감 이력';
COMMENT ON COLUMN usage_history.id IS '번호';
COMMENT ON COLUMN usage_history.monthly_usage_id IS '월별 횟수';
COMMENT ON COLUMN usage_history.generation_id IS '생성 요청';
COMMENT ON COLUMN usage_history.status IS '차감 상태';
COMMENT ON COLUMN usage_history.created_at IS '횟수를 잡은 시각';
COMMENT ON TABLE ad_reward IS '광고 보상';
COMMENT ON COLUMN ad_reward.id IS '번호';
COMMENT ON COLUMN ad_reward.monthly_usage_id IS '월별 횟수';
COMMENT ON COLUMN ad_reward.transaction_id IS '광고 거래 번호';
COMMENT ON COLUMN ad_reward.amount IS '추가 횟수';
COMMENT ON COLUMN ad_reward.rewarded_at IS '보상 시각';
COMMENT ON TABLE reply IS '답글 기록';
COMMENT ON COLUMN reply.id IS '번호';
COMMENT ON COLUMN reply.store_id IS '가게';
COMMENT ON COLUMN reply.generation_id IS '생성 요청';
COMMENT ON COLUMN reply.request_key IS '중복 방지 키';
COMMENT ON COLUMN reply.review IS '리뷰';
COMMENT ON COLUMN reply.content IS '답글';
COMMENT ON COLUMN reply.rating IS '별점';
COMMENT ON COLUMN reply.situation IS '상황';
COMMENT ON COLUMN reply.urgent IS '긴급 여부';
COMMENT ON COLUMN reply.created_at IS '저장 시각';
COMMENT ON TABLE reply_cause IS '답글 원인';
COMMENT ON COLUMN reply_cause.reply_id IS '답글 기록';
COMMENT ON COLUMN reply_cause.cause IS '원인';
COMMENT ON TABLE reply_insight IS '리포트 분석값';
COMMENT ON COLUMN reply_insight.id IS '번호';
COMMENT ON COLUMN reply_insight.reply_id IS '답글 기록';
COMMENT ON COLUMN reply_insight.type IS '분석 종류';
COMMENT ON COLUMN reply_insight.label IS '표시값';
COMMENT ON COLUMN reply_insight.sentiment IS '반응';
COMMENT ON TABLE monthly_report IS '월별 리포트';
COMMENT ON COLUMN monthly_report.id IS '번호';
COMMENT ON COLUMN monthly_report.store_id IS '가게';
COMMENT ON COLUMN monthly_report.year_month IS '기준 월';
COMMENT ON COLUMN monthly_report.summary IS '요약';
COMMENT ON COLUMN monthly_report.improvement IS '고쳐볼 점';
COMMENT ON COLUMN monthly_report.needs_refresh IS '문구 다시 만들기';
COMMENT ON COLUMN monthly_report.published_at IS '도착 시각';
COMMENT ON COLUMN monthly_report.read_at IS '읽은 시각';
COMMENT ON TABLE notification IS '앱 안 알림';
COMMENT ON COLUMN notification.id IS '번호';
COMMENT ON COLUMN notification.member_id IS '회원';
COMMENT ON COLUMN notification.type IS '알림 종류';
COMMENT ON COLUMN notification.title IS '제목';
COMMENT ON COLUMN notification.description IS '내용';
COMMENT ON COLUMN notification.target IS '이동 위치';
COMMENT ON COLUMN notification.dedup_key IS '이벤트 구분 키';
COMMENT ON COLUMN notification.occurred_at IS '받은 시각';
COMMENT ON COLUMN notification.read_at IS '읽은 시각';
COMMENT ON TABLE device_token IS '푸시 기기 토큰';
COMMENT ON COLUMN device_token.id IS '번호';
COMMENT ON COLUMN device_token.member_id IS '회원';
COMMENT ON COLUMN device_token.token IS '기기 토큰';
COMMENT ON COLUMN device_token.updated_at IS '마지막 등록 시각';
COMMENT ON TABLE feedback IS '문의';
COMMENT ON COLUMN feedback.id IS '번호';
COMMENT ON COLUMN feedback.member_id IS '회원';
COMMENT ON COLUMN feedback.request_key IS '중복 방지 키';
COMMENT ON COLUMN feedback.type IS '문의 종류';
COMMENT ON COLUMN feedback.title IS '제목';
COMMENT ON COLUMN feedback.content IS '내용';
COMMENT ON COLUMN feedback.reproduction IS '재현 여부';
COMMENT ON COLUMN feedback.reason IS '어색한 점';
COMMENT ON COLUMN feedback.app_version IS '앱 버전';
COMMENT ON COLUMN feedback.device IS '기기';
COMMENT ON COLUMN feedback.status IS '처리 상태';
COMMENT ON COLUMN feedback.answer IS '답변';
COMMENT ON COLUMN feedback.answered_at IS '답변 시각';
COMMENT ON COLUMN feedback.created_at IS '보낸 시각';
COMMENT ON TABLE feedback_image IS '문의 이미지';
COMMENT ON COLUMN feedback_image.id IS '번호';
COMMENT ON COLUMN feedback_image.feedback_id IS '문의';
COMMENT ON COLUMN feedback_image.position IS '순서';
COMMENT ON COLUMN feedback_image.object_key IS '파일 위치';
