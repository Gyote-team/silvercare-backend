ALTER TABLE schedules ADD COLUMN notification_enabled BOOLEAN NOT NULL DEFAULT TRUE;

-- 기존 복약 일정의 알림 동작은 유지하고 다른 종류는 알림을 끈다.
UPDATE schedules SET notification_enabled = FALSE WHERE schedule_type <> 'MEDICATION';
