-- 진료기록 비교(FC-11)와 AI 작업 실행 이력(FC-15)을 Spring이 소유한다.
-- 상태값은 팀 기준(jobStatus/resultStatus 분리)을 따르고, AI 서버는 이 테이블을 읽고 쓴다.

CREATE TABLE comparisons (
    id UUID PRIMARY KEY,
    request_id VARCHAR(100) NOT NULL,
    patient_id UUID NOT NULL,
    requested_by_user_id UUID NOT NULL,
    current_visit_id UUID NOT NULL,
    previous_visit_id UUID NOT NULL,
    test_item VARCHAR(200),
    job_status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    result_status VARCHAR(20),
    excluded_item_count INTEGER NOT NULL DEFAULT 0,
    -- 제외 사유 코드 목록이다. Spring 엔티티가 그대로 읽을 수 있도록 JSONB 대신
    -- 쉼표로 이은 문자열을 쓴다. 값은 enum 코드뿐이어서 쉼표가 들어가지 않는다.
    excluded_reasons VARCHAR(500),
    current_step VARCHAR(50),
    progress INTEGER,
    failed_step VARCHAR(100),
    error_code VARCHAR(100),
    retryable BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ(6),
    version BIGINT NOT NULL DEFAULT 0,
    -- 같은 요청자가 같은 requestId로 다시 요청하면 기존 비교를 돌려준다.
    CONSTRAINT comparisons_request_key UNIQUE (requested_by_user_id, request_id),
    CONSTRAINT comparisons_job_status_check
        CHECK (job_status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELED')),
    CONSTRAINT comparisons_result_status_check
        CHECK (result_status IS NULL OR result_status IN ('COMPLETE', 'PARTIAL', 'INSUFFICIENT')),
    CONSTRAINT comparisons_progress_check CHECK (progress IS NULL OR progress BETWEEN 0 AND 100),
    CONSTRAINT comparisons_excluded_count_check CHECK (excluded_item_count >= 0),
    -- 같은 방문끼리는 비교하지 않는다. 서비스에서 400으로 막고 DB에서 한 번 더 받친다.
    CONSTRAINT comparisons_distinct_visit_check CHECK (current_visit_id <> previous_visit_id),
    CONSTRAINT comparisons_patient_fk FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT comparisons_requester_fk FOREIGN KEY (requested_by_user_id) REFERENCES users (id),
    CONSTRAINT comparisons_current_visit_fk FOREIGN KEY (current_visit_id) REFERENCES visits (id),
    CONSTRAINT comparisons_previous_visit_fk FOREIGN KEY (previous_visit_id) REFERENCES visits (id)
);

CREATE INDEX comparisons_patient_created_idx ON comparisons (patient_id, created_at DESC, id DESC);
CREATE INDEX comparisons_queue_idx ON comparisons (job_status, created_at);

CREATE TABLE comparison_items (
    id UUID PRIMARY KEY,
    comparison_id UUID NOT NULL,
    test_name VARCHAR(200) NOT NULL,
    previous_source_item_id UUID,
    current_source_item_id UUID,
    previous_raw_name VARCHAR(200),
    current_raw_name VARCHAR(200),
    -- 원본 값은 표기 그대로 보존한다. 변환 값은 단위 검증을 통과한 경우에만 채운다.
    original_previous_value VARCHAR(500),
    original_previous_unit VARCHAR(50),
    original_current_value VARCHAR(500),
    original_current_unit VARCHAR(50),
    comparison_value_previous NUMERIC(20, 6),
    comparison_value_current NUMERIC(20, 6),
    comparison_unit VARCHAR(50),
    difference NUMERIC(20, 6),
    change_type VARCHAR(20),
    match_status VARCHAR(20) NOT NULL,
    match_confidence NUMERIC(5, 4),
    unit_status VARCHAR(20) NOT NULL,
    conversion_rule_version VARCHAR(50),
    not_comparable_reason VARCHAR(100),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT comparison_items_match_status_check CHECK (match_status IN ('MATCHED', 'UNMATCHED')),
    CONSTRAINT comparison_items_unit_status_check
        CHECK (unit_status IN ('VALID', 'CONVERTED', 'NOT_COMPARABLE')),
    CONSTRAINT comparison_items_change_type_check
        CHECK (change_type IS NULL OR change_type IN ('INCREASED', 'DECREASED', 'UNCHANGED')),
    CONSTRAINT comparison_items_confidence_check
        CHECK (match_confidence IS NULL OR match_confidence BETWEEN 0 AND 1),
    -- 단위가 검증되지 않은 항목은 변화량을 갖지 않는다(FC-11 요구사항).
    CONSTRAINT comparison_items_not_comparable_check
        CHECK (unit_status <> 'NOT_COMPARABLE' OR (difference IS NULL AND change_type IS NULL)),
    -- 변환했을 때만 규칙 버전을 남긴다.
    CONSTRAINT comparison_items_conversion_version_check
        CHECK ((unit_status = 'CONVERTED') = (conversion_rule_version IS NOT NULL)),
    CONSTRAINT comparison_items_comparison_fk
        FOREIGN KEY (comparison_id) REFERENCES comparisons (id) ON DELETE CASCADE,
    CONSTRAINT comparison_items_previous_source_fk
        FOREIGN KEY (previous_source_item_id) REFERENCES extracted_items (id) ON DELETE SET NULL,
    CONSTRAINT comparison_items_current_source_fk
        FOREIGN KEY (current_source_item_id) REFERENCES extracted_items (id) ON DELETE SET NULL
);

CREATE INDEX comparison_items_comparison_idx ON comparison_items (comparison_id, test_name, id);

CREATE TABLE comparison_citations (
    id UUID PRIMARY KEY,
    comparison_item_id UUID NOT NULL,
    side VARCHAR(10) NOT NULL,
    document_id UUID NOT NULL,
    source_item_id UUID,
    page_no INTEGER,
    source_text TEXT NOT NULL,
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT comparison_citations_side_check CHECK (side IN ('PREVIOUS', 'CURRENT')),
    CONSTRAINT comparison_citations_item_side_key UNIQUE (comparison_item_id, side),
    CONSTRAINT comparison_citations_item_fk
        FOREIGN KEY (comparison_item_id) REFERENCES comparison_items (id) ON DELETE CASCADE,
    CONSTRAINT comparison_citations_document_fk FOREIGN KEY (document_id) REFERENCES documents (id),
    CONSTRAINT comparison_citations_source_fk
        FOREIGN KEY (source_item_id) REFERENCES extracted_items (id) ON DELETE SET NULL
);

-- AI 작업 한 번의 실행이다. 재시도는 같은 request_id에 execution_no를 올려 새 행으로 남기고
-- 이전 실행 이력은 지우지 않는다(FC-15-01-01).
CREATE TABLE ai_operation_executions (
    id UUID PRIMARY KEY,
    request_id VARCHAR(100) NOT NULL,
    execution_no INTEGER NOT NULL,
    patient_id UUID NOT NULL,
    requested_by_user_id UUID NOT NULL,
    operation_type VARCHAR(30) NOT NULL,
    target_id UUID,
    job_status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    result_status VARCHAR(20),
    current_step VARCHAR(50),
    progress INTEGER,
    failed_step VARCHAR(100),
    error_code VARCHAR(100),
    retryable BOOLEAN NOT NULL DEFAULT FALSE,
    -- 근거 부족은 시스템 실패가 아니므로 job_status는 SUCCEEDED로 두고 여기에 사유를 남긴다.
    missing_evidence_types JSONB,
    available_actions JSONB,
    retry_reason VARCHAR(100),
    idempotency_key VARCHAR(100),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ai_operation_executions_request_no_key UNIQUE (request_id, execution_no),
    CONSTRAINT ai_operation_executions_execution_no_check CHECK (execution_no >= 1),
    CONSTRAINT ai_operation_executions_type_check
        CHECK (operation_type IN ('DOCUMENT_EXPLANATION', 'RESULT_DOCUMENT', 'COMPARISON')),
    CONSTRAINT ai_operation_executions_job_status_check
        CHECK (job_status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELED')),
    CONSTRAINT ai_operation_executions_result_status_check
        CHECK (result_status IS NULL OR result_status IN ('COMPLETE', 'PARTIAL', 'INSUFFICIENT')),
    CONSTRAINT ai_operation_executions_progress_check
        CHECK (progress IS NULL OR progress BETWEEN 0 AND 100),
    -- 실패가 아닌 실행에 실패 단계가 남지 않게 한다.
    CONSTRAINT ai_operation_executions_failed_step_check
        CHECK (job_status = 'FAILED' OR failed_step IS NULL),
    CONSTRAINT ai_operation_executions_patient_fk FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT ai_operation_executions_requester_fk
        FOREIGN KEY (requested_by_user_id) REFERENCES users (id)
);

-- 같은 idempotencyKey로 들어온 재시도는 새 실행을 만들지 않고 기존 실행을 돌려준다.
CREATE UNIQUE INDEX ai_operation_executions_idempotency_key
    ON ai_operation_executions (request_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX ai_operation_executions_latest_idx
    ON ai_operation_executions (request_id, execution_no DESC);
CREATE INDEX ai_operation_executions_queue_idx
    ON ai_operation_executions (job_status, created_at);
