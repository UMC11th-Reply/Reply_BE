ALTER TABLE admin_account ADD COLUMN temp boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN admin_account.temp IS '비밀번호를 변경해야 하는 임시 관리자 계정';
