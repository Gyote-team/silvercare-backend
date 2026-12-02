-- 기존 행의 유형별 값은 유지하고, 이후 INSERT는 알림 설정을 명시하도록 한다.
ALTER TABLE schedules ALTER COLUMN notification_enabled DROP DEFAULT;
