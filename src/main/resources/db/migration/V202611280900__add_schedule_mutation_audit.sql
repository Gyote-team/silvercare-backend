-- 기존 파일은 수정하지 않고 일정 변경·삭제의 실제 처리자를 보존한다.
ALTER TABLE schedules ADD COLUMN updated_by_user_id UUID REFERENCES users(id);
ALTER TABLE schedules ADD COLUMN deleted_by_user_id UUID REFERENCES users(id);

-- 이전 PUT 취소도 DELETE 취소와 동일한 소프트 삭제 형태로 정규화한다.
-- 과거 처리자는 추측해 채우지 않으며 기존 updated_at을 보존한다.
UPDATE schedules SET deleted_at = updated_at, version = version + 1
WHERE status = 'CANCELLED' AND deleted_at IS NULL;
