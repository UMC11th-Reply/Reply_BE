-- 생성 중에는 시도 번호만, 성공 후에는 검증을 마친 답글과 분류만 보관한다.
CREATE TABLE generation_cache (
    member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
    context_hash varchar(64) NOT NULL,
    attempt_id uuid UNIQUE,
    result jsonb,
    expires_at timestamptz,
    PRIMARY KEY (member_id, context_hash),
    CHECK ((attempt_id IS NOT NULL AND result IS NULL AND expires_at IS NULL)
        OR (attempt_id IS NULL AND result IS NOT NULL AND expires_at IS NOT NULL))
);
CREATE INDEX idx_generation_cache_expiry ON generation_cache(expires_at) WHERE expires_at IS NOT NULL;
