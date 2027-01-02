-- 트랜잭션 전용 임시 테이블로 12/28 ERD의 B103 계약을 검증한다.
CREATE TEMP TABLE member (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE store (
    id bigint PRIMARY KEY,
    member_id bigint NOT NULL UNIQUE REFERENCES member(id)
) ON COMMIT DROP;
CREATE TEMP TABLE reply (
    id bigint PRIMARY KEY,
    store_id bigint NOT NULL REFERENCES store(id),
    content text NOT NULL
) ON COMMIT DROP;
CREATE TEMP TABLE tone_profile (
    member_id bigint PRIMARY KEY REFERENCES member(id) ON DELETE CASCADE,
    selected_tone varchar(20) NOT NULL DEFAULT 'FRIENDLY'
        CHECK (selected_tone IN ('FRIENDLY','POLITE','SIMPLE','CHEERFUL','PERSONAL')),
    use_accepted_replies boolean NOT NULL DEFAULT true
) ON COMMIT DROP;
CREATE TEMP TABLE tone_sample (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
    content varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
) ON COMMIT DROP;

INSERT INTO member VALUES (1), (2);
INSERT INTO store VALUES (11, 1), (22, 2);
