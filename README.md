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

## 원본 저장소 설정

- `STORAGE_TYPE`을 비우거나 `local`로 두면 `STORAGE_LOCAL_ROOT` 폴더에 저장합니다. `s3`이면 `S3_BUCKET`에 저장하며, 버킷이 비어 있으면 앱이 시작되지 않습니다.
- `STORAGE_TYPE`은 앞뒤 공백과 대소문자를 무시합니다. `local`·`s3`가 아닌 값이면 앱이 시작되지 않고 "STORAGE_TYPE은 local 또는 s3만 쓸 수 있습니다." 오류를 냅니다.
- `AWS_REGION`을 비우면 `ap-northeast-2`를 사용합니다.
- 인증은 AWS SDK 기본 자격 증명 체인을 사용합니다. 로컬은 `AWS_ACCESS_KEY_ID`·`AWS_SECRET_ACCESS_KEY` 환경변수, 배포 서버는 IAM 역할을 씁니다. 액세스 키를 설정 파일이나 코드에 두지 않습니다.
- Cloudflare R2, MinIO 같은 S3 호환 저장소는 `S3_ENDPOINT`에 `https://` 같은 스킴을 포함한 주소를 넣습니다(R2는 `AWS_REGION=auto`). 비우면 AWS 기본 주소를 사용합니다.

### 전환 절차 (local → s3)

로컬 원본의 `STORAGE_LOCAL_ROOT` 기준 상대 경로(`documents/...`, `voice/...`)가 그대로 S3 키가 됩니다.

1. 앱을 멈춥니다.
2. `aws s3 sync <STORAGE_LOCAL_ROOT> s3://<S3_BUCKET>/`로 기존 원본을 올립니다. 자격 증명은 `aws configure` 또는 서버 IAM 역할을 씁니다.
3. Spring과 AI 서버 모두 `STORAGE_TYPE=s3`로 바꿉니다.
4. 다시 띄우고 예전 문서 하나를 열어 봅니다.

> ⚠️ 원본을 옮기지 않고 s3로 켜면 예전 문서·음성이 "원본 없음"으로 보입니다.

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

`GET /api/schedules`는 `from=YYYY-MM-DD`, `to=YYYY-MM-DD`, `cursor`, `cursorMode`를 지원합니다. 날짜는 한국 시간의 양끝 날짜를 포함합니다. 한 행은 한 시간대의 일정 규칙이며 반복 회차를 여러 행으로 펼치지 않습니다. 단발 일정은 `startsAt`이 기간 안에 있어야 하고, 반복 일정은 기간 안에 실제 회차가 있어야 합니다. `endsAt`만 겹치는 단발 일정은 제외합니다.

기간을 지정하거나 `cursorMode=true`를 보내면 커서 조회입니다. 기간 없이도 명시적인 `cursorMode=true`로 전체 일정을 커서 조회할 수 있습니다. 커서 모드에서는 `page=0`만 허용하며 응답의 `page`도 항상 0입니다. 화면의 이전·다음 결과 번호는 클라이언트의 커서 이력으로 관리합니다. 최초 요청은 cursor를 생략하고, 다음 요청은 같은 대상·기간과 응답의 `nextCursor`를 보냅니다. 대상·기간을 바꾸면 커서 이력을 버려야 합니다. 잘못된 날짜·역전 기간·조건이 다른 커서는 400입니다.

커서 응답은 `totalCount=null`, `hasMore`, `nextCursor`를 반환합니다. 정확한 전체 건수를 세거나 근사치를 꾸며내지 않습니다. 200행씩 최대 5개 배치(후보 1,000개)를 검사하고, 결과 `size`개와 다음 일치 항목이 확인되면 더 읽지 않습니다. 다음 커서는 마지막 **검사 위치**이므로 다음 요청에서 이미 검사한 후보를 다시 읽지 않습니다. 실제 일치 여부는 반복 간격에 따라 달라지므로, 상한까지 일치 항목이 없으면 `items=[]`, `hasMore=true`, `nextCursor`가 나올 수 있습니다. 이 경우 검색이 끝난 빈 목록으로 판단하지 않고 다음 커서로 이어서 확인해야 합니다. `hasMore=false`일 때는 `nextCursor=null`입니다. 결과 누락을 막기 위해 다음 응답에 사용할 일치 항목을 커서로 건너뛰지 않습니다.

날짜·cursorMode 없이 호출하는 기존 `page/size` API는 기존 DB 페이지 조회와 정확한 `totalCount`를 유지하며, `hasMore`를 추가하고 `nextCursor=null`을 반환합니다. 이 모드의 cursor 요청은 400입니다. 따라서 기존 호출이 암묵적으로 전체 기간 검사로 전환되지 않습니다. 기간 조회의 `from` 생략 시 2000-01-01, `to` 생략 시 2100-12-31을 사용합니다. 기간 없는 명시적 커서 조회에는 이 날짜 필터를 적용하지 않습니다.

### 일정별 복약 알림 설정

일정 생성·수정 및 후보 승인 요청의 각 일정에 `notificationEnabled`를 지정할 수 있습니다. 복약 일정에만 적용하며 목록·상세 응답에도 반환합니다. 생성 시 생략하면 복약은 켜짐, 다른 일정은 꺼짐입니다. 수정 시 생략하면 기존 설정을 유지합니다. 다른 종류에 `true`를 보내면 400입니다.

알림을 끄거나 반복 시각·상태를 바꾸면 기존 대기 푸시를 같은 트랜잭션에서 취소합니다. 발송 전에도 설정을 재검증하고, 다시 켜도 취소된 발송 건을 되살리지 않습니다. 이미 발송한 알림과 일정 자체는 보존합니다. 브라우저 푸시 구독은 별도 설정이며, 일정 알림을 켜도 구독하지 않은 브라우저의 권한을 요청하지 않습니다.

기존 DB에는 `V202612012235__add_schedule_notification_preference.sql`과 `V202612020956__remove_schedule_notification_default.sql`을 순서대로 적용합니다. 기존 복약 일정은 켜짐을 유지하고, 비복약 일정은 꺼짐을 유지합니다. 두 번째 마이그레이션은 기존 값을 바꾸지 않고 INSERT 기본값만 제거하므로 이후 SQL 입력은 `notification_enabled`를 명시해야 합니다. 이미 적용된 첫 번째 파일은 수정하지 않습니다.

수동 일정의 종류를 복약에서 다른 종류로 바꿀 때에도 대기 푸시를 취소합니다. 다른 종류를 복약으로 바꾸며 설정을 생략한 경우는 켜짐으로 초기화하고, 기존 복약 일정의 일반 수정에서 설정을 생략하면 이전 값을 유지합니다.
