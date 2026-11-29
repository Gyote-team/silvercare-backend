-- 클라이언트 requestId는 사용자별 멱등 키이므로 사용자 간 재사용을 허용하지 않는다.
ALTER TABLE ai_operation_executions
    DROP CONSTRAINT ai_operation_executions_request_no_key;

ALTER TABLE ai_operation_executions
    ADD CONSTRAINT ai_operation_executions_requester_request_no_key
        UNIQUE (requested_by_user_id, request_id, execution_no);

DROP INDEX IF EXISTS ai_operation_executions_idempotency_key;

CREATE UNIQUE INDEX ai_operation_executions_requester_idempotency_key
    ON ai_operation_executions (requested_by_user_id, request_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

DROP INDEX IF EXISTS ai_operation_executions_latest_idx;

CREATE INDEX ai_operation_executions_requester_latest_idx
    ON ai_operation_executions (requested_by_user_id, request_id, execution_no DESC);
