-- 재생성 중에도 최초 성공 상태를 유지하고, 만료된 호출의 뒤늦은 응답을 구분한다.
ALTER TABLE generation ADD COLUMN attempt_id uuid;
CREATE INDEX idx_generation_active ON generation (updated_at) WHERE attempt_id IS NOT NULL;

-- 같은 리뷰의 무료 판정(input_hash)과 전체 요청의 동일성 검사를 분리한다.
-- 회원과 요청 키별로 최초 요청의 해시만 저장한다. 고객 리뷰 원문은 저장하지 않는다.
CREATE TABLE generation_request (
    member_id bigint NOT NULL REFERENCES member(id) ON DELETE CASCADE,
    request_key uuid NOT NULL,
    request_hash varchar(64) NOT NULL,
    generation_id bigint NOT NULL REFERENCES generation(id) ON DELETE CASCADE,
    PRIMARY KEY (member_id, request_key)
);
CREATE INDEX idx_generation_request_generation ON generation_request(generation_id);
