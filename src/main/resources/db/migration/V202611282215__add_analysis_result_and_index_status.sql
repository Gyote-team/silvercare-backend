-- 분석 결과 완전성과 문서 검색 인덱스 처리 상태를 기록한다. 기존 행은 NULL로 둔다.
-- 세 칼럼 모두 AI 서버가 기록하고 Spring은 읽기만 한다.
ALTER TABLE document_analyses
    ADD COLUMN analysis_result_status VARCHAR(20);

-- CHECK 값을 바꾸면 ResultStatus enum과 ai_result_documents CHECK도 같이 바꾼다.
ALTER TABLE document_analyses
    ADD CONSTRAINT document_analyses_analysis_result_status_check CHECK (analysis_result_status IS NULL OR analysis_result_status IN ('COMPLETE', 'PARTIAL', 'INSUFFICIENT'));

ALTER TABLE documents
    ADD COLUMN index_status VARCHAR(20);

-- AI 색인 결과 INDEXED는 READY로 기록한다.
ALTER TABLE documents
    ADD CONSTRAINT documents_index_status_check CHECK (index_status IS NULL OR index_status IN ('PENDING', 'INDEXING', 'READY', 'SKIPPED', 'FAILED'));

-- index_error_code는 index_status가 FAILED일 때만 채운다. SKIPPED 사유는 AI 로그에 남긴다.
ALTER TABLE documents
    ADD COLUMN index_error_code VARCHAR(100);

-- 색인 대기·진행 중인 문서를 오래된 순으로 찾을 때 쓴다.
CREATE INDEX documents_index_status_pending_idx ON documents (index_status, updated_at) WHERE index_status IN ('PENDING', 'INDEXING');
