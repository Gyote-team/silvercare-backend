# 네이버·Google 로그인 설정

기존 카카오 로그인에 네이버 OAuth 2.0과 Google OpenID Connect를 추가한다. 각 제공자의 클라이언트 ID와 시크릿이 모두 설정된 경우에만 해당 로그인을 활성화하며, 활성화 여부는 `/api/auth/config`에서 전달한다.

## 환경변수

- `NAVER_CLIENT_ID`, `NAVER_CLIENT_SECRET`
- `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`

실제 키는 서버 환경변수에만 저장한다. `.env.example`에는 빈 항목만 둔다.

## 등록할 콜백 주소

- 네이버: `https://서비스주소/login/oauth2/code/naver`
- Google: `https://서비스주소/login/oauth2/code/google`

로컬 테스트를 할 때는 사용하는 로컬 서버 주소의 콜백도 각 개발자 콘솔에 따로 등록한다. 프록시의 전달 헤더와 `FRONTEND_ORIGIN`은 실제 서비스 주소에 맞춘다.

## 인증과 계정

- Google ID 토큰의 서명·발급자·대상·nonce 검증은 Spring Security의 OIDC 처리를 사용한다.
- 네이버 토큰 요청에는 기존 인가 요청의 `state`를 포함한다. HTTP 200으로 반환된 OAuth 오류도 인증 실패로 처리한다.
- 네이버·Google 식별자는 제공자 이름으로 구분한다. 기존 카카오 식별자는 유지하며 이메일이 같아도 계정을 자동 병합하지 않는다.
- 인증 성공 후 기존 역할 선택·계정 전환 흐름을 사용한다. 잠기거나 탈퇴한 계정은 로그인하지 못한다.
- 인증 오류 로그에는 오류 코드만 남기고 토큰·시크릿·원본 응답은 기록하지 않는다.

네이버 일반 사용자 로그인은 개발자센터의 검수가 별도로 필요하다. 앱 등록 계정으로 로그인한 결과를 일반 사용자 공개 완료로 해석하지 않는다. Google도 콘솔의 테스트·프로덕션 공개 상태를 별도로 관리한다.
