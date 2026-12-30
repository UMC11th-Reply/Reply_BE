-- local, dev에서만 실행하는 테스트용 데이터. 1번 회원과 빈 가게
INSERT INTO member (id) OVERRIDING SYSTEM VALUE VALUES (1) ON CONFLICT DO NOTHING;
INSERT INTO store (member_id) VALUES (1) ON CONFLICT DO NOTHING;
-- 다음 가입 번호가 1번과 겹치지 않게 맞춘다
SELECT setval(pg_get_serial_sequence('member', 'id'), (SELECT max(id) FROM member));
