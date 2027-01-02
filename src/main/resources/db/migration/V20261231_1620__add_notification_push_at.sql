-- 알림마다 푸시를 한 번만 보내게 보낼 시각을 남기고, 보내기 직전에 비운다 (D108)
ALTER TABLE notification ADD COLUMN push_at timestamptz;
COMMENT ON COLUMN notification.push_at IS '푸시를 보낼 시각. 보내기 직전에 NULL로 바꾼다';
CREATE INDEX idx_notification_push ON notification (push_at) WHERE push_at IS NOT NULL;
