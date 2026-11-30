-- 복약 회차·수신 역할·기기별 중복 방지와 앱 알림 연결. 기존 발송 이력은 보존한다.
CREATE TABLE web_push_subscriptions (
 id UUID PRIMARY KEY,
 recipient_user_id UUID NOT NULL REFERENCES users(id),
 endpoint_hash VARCHAR(64) NOT NULL UNIQUE,
 endpoint TEXT NOT NULL,
 p256dh VARCHAR(100) NOT NULL,
 auth VARCHAR(30) NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at TIMESTAMPTZ(6) NOT NULL,
 updated_at TIMESTAMPTZ(6) NOT NULL
);
CREATE INDEX web_push_subscriptions_recipient_idx ON web_push_subscriptions(recipient_user_id) WHERE active;
ALTER TABLE notifications ADD COLUMN dedup_key VARCHAR(200);
UPDATE notifications SET dedup_key='legacy:' || id::text;
ALTER TABLE notifications ALTER COLUMN dedup_key SET NOT NULL;
ALTER TABLE notifications ADD CONSTRAINT notifications_dedup_key UNIQUE(dedup_key);
ALTER TABLE notifications ADD COLUMN subscription_id UUID REFERENCES web_push_subscriptions(id);
ALTER TABLE notifications ADD COLUMN source_notification_id UUID REFERENCES system_notifications(id);
ALTER TABLE system_notifications ADD COLUMN medication_notification_id UUID UNIQUE REFERENCES notifications(id);
CREATE INDEX notifications_push_pending_idx ON notifications(created_at,id) WHERE channel='PUSH' AND status='PENDING';
