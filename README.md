# 🩺 SilverCare AI · Spring Backend

고령 사용자와 보호자의 건강기록·병원 방문·의료 서류를 지원하는 Spring Boot 백엔드입니다. 화면은 [`../frontend`](../frontend)(Next.js)가 담당합니다.

> 🔐 비밀값은 코드나 Git에 넣지 않습니다. `.env.example`을 복사해 `.env`를 만들고 각 값을 채워 주세요.

## 현재 범위

- **구현됨**: 카카오 로그인, JWT/세션 인증, 최초 역할 선택, 개인-보호자 연결 관리
- **구조 준비됨**: 건강기록, 방문, 문서, 할 일·일정·복약 알림, 타임라인, 음성 녹음
- **별도 레포**: OCR, STT, LLM, RAG 등 Python AI 서버

## 문서 안내

문서마다 한 가지 기준만 관리합니다.

- [아키텍처와 데이터 운영](docs/architecture-and-data.md): Spring·Python 경계, CQRS 적용 범위, 데이터·권한 원칙
- [개발 규약](docs/development-convention.md): 패키지 구조·파일 배치, Command·Query, 예외 처리, DB 변경 규칙
- [팀 개발 가이드](docs/team-development-guide.md): 실행, 브랜치, PR, 테스트 절차

## 권한 원칙

- 개인은 자신의 데이터를 열람할 수 있습니다.
- 보호자는 대상 개인과의 연결이 `ACTIVE`일 때만 그 개인의 전체 문서·정보를 열람할 수 있습니다.
- `REQUESTED`, `REJECTED`, `CANCELED`, `REVOKED` 상태에서는 보호자 열람을 허용하지 않습니다.
- 별도 열람 동의 도메인은 두지 않으며, 쓰기 권한은 각 기능의 유스케이스에서 판단합니다.

## 실행

```powershell
cd backend
docker compose up -d
.\run.ps1
```

- API 및 카카오 콜백: `http://localhost:8080`
- 웹 화면: `http://localhost:3000`

## 테스트

```powershell
.\mvnw.cmd clean test
```

현재 테스트는 사용자·보호자 연결·보안 설정·공통 예외 응답을 포함합니다.

## 복약 알림 실행 설정

- Flyway가 복약 발송 중복 키와 웹 푸시 구독 테이블을 추가합니다. 기존 발송 이력은 보존합니다.
- `MEDICATION_NOTIFICATIONS_ENABLED=true`이면 30초마다 확인합니다. 현재 시각부터 5분 이내에 도래한 예정 복약 회차만 처리하며, 오래 지난 회차를 한꺼번에 보내지 않습니다.
- 수동 실행은 `POST /internal/notifications/medication`에 별도 `X-Internal-Token` 헤더를 보냅니다. `MEDICATION_INTERNAL_TOKEN`이 비어 있으면 내부 호출을 허용하지 않습니다. 일반 사용자 JWT로는 실행할 수 없습니다.
- 앱 내 알림은 웹 푸시 설정 없이 동작합니다. `GET /api/notifications`와 기존 읽음 API를 사용하며, 연결 해제·일정 삭제 후에는 접근 권한을 다시 검증합니다.
- 브라우저 푸시는 `WEB_PUSH_ENABLED=true`, `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT`(예: mailto:운영이메일)을 함께 설정해야 사용할 수 있습니다. VAPID는 OpenAI API 키와 관계없는 웹 푸시용 키 쌍입니다. 비밀키는 서버에만 둡니다.
- 배포 화면은 HTTPS가 필요하며 localhost에서도 개발할 수 있습니다. 사용자가 종 메뉴에서 직접 허용한 현재 역할 계정에만 구독합니다. 계정 전환 후 다시 켜면 해당 브라우저 구독을 현재 계정으로 옮깁니다.
- 푸시에는 암호화된 알림·수신자 식별자만 보냅니다. 서비스 워커가 현재 로그인·ACTIVE 권한을 확인한 뒤 일반 문구를 표시하며, 약 이름·기록 본문은 잠금 화면에 넣지 않습니다.
- 앱 내 알림과 푸시 실패를 분리해 저장합니다. 만료된 404/410 구독은 비활성화하며, 불명확한 네트워크 실패는 자동 재전송하지 않습니다. 외부 푸시 서비스와 DB를 하나의 트랜잭션으로 묶을 수 없으므로 전송 직후 서버가 종료되는 경계에서는 브라우저의 동일 알림 태그로 중복 표시를 줄입니다.

### 일정 기간 검색과 커서

`GET /api/schedules`는 기존 `page/size`를 유지하면서 `from=YYYY-MM-DD`, `to=YYYY-MM-DD`, `cursor`를 지원합니다. 한국 시간의 시작일과 종료일을 모두 포함하며, 기간 전에 시작한 복약 반복도 해당 기간에 실제 회차가 있으면 포함합니다. 한 행은 한 시간대의 일정 규칙이고 반복 회차를 여러 행으로 펼치지 않습니다. 정렬은 `startsAt`, `scheduleId` 오름차순입니다.

응답의 `nextCursor`가 있으면 같은 대상·기간으로 다음 페이지를 요청할 수 있습니다. 커서와 0이 아닌 `page`는 함께 사용할 수 없습니다. 대상 또는 기간을 바꾸면 커서를 버려야 합니다. 잘못된 날짜·기간·커서는 공통 400 응답입니다. `totalCount`는 해당 기간에 맞는 전체 일정 규칙 수입니다. DB 후보를 200행씩 읽어 정확한 반복 간격을 확인하므로, 데이터가 많은 개인의 넓은 기간 검색은 추가 조회 비용이 있습니다.
