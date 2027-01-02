-- 지운 알림이 같은 이벤트로 다시 생기지 않게 dedup_key를 남기고 목록에서만 뺀다 (D108)
ALTER TABLE notification ADD COLUMN deleted_at timestamptz;
COMMENT ON COLUMN notification.deleted_at IS '삭제 시각';
