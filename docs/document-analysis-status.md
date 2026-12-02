# 문서 분석 완료 상태와 원문 보기

문서 분석·청킹·임베딩 완료와 별도 설명 생성 작업을 구분한다. 최신 분석이 `SUCCEEDED`이고 해당 분석의 `EXPLANATION` 작업이 없으면 문서 목록·상세 상태는 `NOT_REQUESTED`를 반환한다. 실제 설명 작업이 있으면 그 작업의 상태를 우선한다.

`NOT_REQUESTED`는 조회 응답에만 사용하는 값이다. DB의 `ai_runs.status`에 저장하거나 설명 생성 성공으로 해석하지 않는다. 스키마 변경은 없다. 분석만 완료된 문서도 기존 문서 기반 AI 채팅에서 질문할 수 있다. 이번 수정은 별도 자동 설명 생성기를 추가하지 않는다.

## 원본 파일

`GET /api/documents/{documentId}`는 기존대로 JSON 상세 정보를 반환한다.

`GET /api/documents/{documentId}/original`은 로그인 사용자와 현재 문서 접근 권한을 검사한 뒤 짧은 서명 URL로 302 이동한다. 삭제된 문서나 해제된 보호자 관계는 기존 조회 권한 검사로 차단한다. 응답은 `Cache-Control: no-store`와 `Referrer-Policy: no-referrer`를 사용한다. 원본 파일을 공개하거나 장기 URL을 저장하지 않는다.

프런트엔드는 `NOT_REQUESTED`를 분석 완료로 표시하고, 상태 응답의 `originalDocumentUrl`을 원문 열기에 사용해야 한다. 백엔드 수정 후 대응하는 프런트엔드 수정도 함께 반영한다.
