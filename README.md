# haedal-be

Haedal(해달) 백엔드 - Spring Boot 기반 API 서버.

> 📚 **기획·설계 문서: [haedal-docs](https://github.com/KNU-HAEDAL-Website-v3/haedal-docs)에 집약. 프로젝트 첫 진입 시 docs 레포 선행 정독 권장.**

## 실행법

JDK 21과 Docker를 준비한다. [Google Cloud의 OAuth 클라이언트](https://console.cloud.google.com/auth/clients)에서 웹 애플리케이션을 만들고 승인된 리디렉션 URI에 `http://localhost:8080/api/auth/callback`을 등록한다. 앱이 테스트 상태이면 로그인할 Google 계정을 테스트 사용자로 추가한다.

IntelliJ 실행 구성 또는 서버 프로세스 환경변수로 `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`을 설정한다. 두 값은 필수다. 클라이언트 보안 비밀번호는 백엔드에만 둔다. 로컬 Gradle 실행은 운영 Compose용 `.env`를 자동으로 읽지 않는다.

```bash
# 서버 디렉토리에서 실행
# 1. DB 띄우기 (최초 1회 이후엔 자동 재사용)
docker compose up -d --wait

# 2. 서버 실행
./gradlew bootRun
```

프론트 디렉토리에서 `npm run dev`를 실행하고 `http://localhost:5173`에서 **로그인 → Google로 로그인**을 선택한다. 같은 브라우저에서 `http://localhost:8080/api/auth/me`로 계정 상태를 확인한다.

- API 문서(Swagger UI): http://localhost:8080/swagger-ui/index.html - 프론트 계약의 기준
- 로컬 시더 계정은 샘플 데이터 전용이다. 로그인은 Google 계정으로만 가능하다.
- 테스트: `./gradlew test` - Testcontainers로 MySQL 구동, Docker 실행 필수
- 종료: `Ctrl+C` (서버), `docker compose down` (DB - 데이터는 볼륨에 유지됨)
- 트러블슈팅: 최다 사례는 3306 포트 충돌(로컬에 다른 MySQL이 떠 있는 경우) → `docker compose ps`, `lsof -i :3306`로 확인
- MySQL 8.4는 전용 볼륨 `haedal-mysql-data`를 사용한다. 빈 DB에서 서버를 처음 실행하면 Flyway가 스키마를 생성한다.

## 기술 스택

| 항목 | 값 |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 4.1 (Spring Framework 7, Jackson 3) |
| Build | Gradle |
| DB | MySQL 8.4 (로컬: Docker) |
| DB 마이그레이션 | Flyway - `src/main/resources/db/migration/V{n}__{설명}.sql`, Hibernate `ddl-auto: validate` (DB를 고치지 않고 대조만) |
| API 명세 | springdoc-openapi 3.x → `/swagger-ui/index.html`, `/v3/api-docs` |
| 테스트 | JUnit 5 + MockMvc + Testcontainers(MySQL) - `src/test/java/kr/haedal/website/ondal/support/` 참고 |

## 운영 배포 (해달 서버)

- 위치: 공용 서버 `/opt/haedal/3-haedal-haedal/haedal-be` (git clone, `main` 추적) - JDK 불필요, 이미지 안에서 빌드
- 주소: API `https://haedal-api.knu-haedal-dev.com` · FE `https://www.knu-haedal-dev.com`
- 트래픽 경로: Cloudflare Tunnel(`0-haedal-infra/cloudflared`) → nginx(`0-haedal-infra/nginx`, 컨테이너 `nginx`, :80) → 외부 도커 네트워크 `ngx_to_srv` → `haedal-be:8080`
  - nginx 설정: `/opt/haedal/0-haedal-infra/nginx/conf.d/haedal-api.conf` - `client_max_body_size 15m`(zip 10MB + multipart 여유), `X-Forwarded-Proto https` 고정(nginx는 :80으로 받으므로 `$scheme`을 쓰면 http가 됨)
  - TLS 종단·HTTPS 강제(Always Use HTTPS)는 Cloudflare 대시보드 - 앱은 HTTP만 받고 `forward-headers-strategy: framework`로 https 를 인지
- 인증은 Google OIDC를 사용한다. 운영용 리디렉션 URI도 Google Cloud에 등록한다. 프론트의 `.env.production`은 `VITE_API_URL=https://haedal-api.knu-haedal-dev.com`을 사용한다. 배포 환경에 별도로 지정한 값이 있으면 함께 확인한다.
- DB: 같은 compose의 `db` 컨테이너(MySQL 8.4), 볼륨 `haedal-mysql-data` - 서버 루프백 `127.0.0.1:13306`에만 열림(LAN·외부 미노출). DBeaver 등 도구는 SSH 터널(`192.168.0.3`) → Host `localhost`, Port `13306`, DB·계정 `haedal`, 비밀번호는 `.env`의 `DB_PASSWORD`
- 제출 파일: 볼륨 `haedal-uploads` → 컨테이너 `/app/uploads`
- 인프라 소유: `0-haedal-infra`는 인프라 담당 관리 - nginx 설정 변경은 협의 후, 서버 안내는 `/opt/haedal/SERVER-GUIDE.md`

### 절차

| 단계 | 명령 (서버, 레포 루트) |
|---|---|
| 최초 1회 | `cp .env.example .env` 후 Google OAuth 두 값과 `DB_PASSWORD` 채우기 (`openssl rand -base64 24`) |
| 배포·재배포 | `git pull && sudo docker compose up -d --build` (.env의 `COMPOSE_FILE`이 prod 파일을 지정) |
| .env 변경 반영 | `sudo docker compose up -d` (컨테이너 재생성 - `restart`만으로는 미반영) |
| 로그 | `sudo docker compose logs -f haedal-be` |
| 확인 | `curl https://haedal-api.knu-haedal-dev.com/api/health` → `{"status":"UP"}` |
| nginx 설정 변경 후 | `sudo docker exec nginx nginx -t && sudo docker exec nginx nginx -s reload` |
| 기존 PostgreSQL에서 전환 | 쓰기를 중지하고 기존 DB와 업로드 파일을 백업한다. 별도 MySQL DB에 Flyway로 스키마를 생성한 뒤 업무 데이터만 변환해 이관한다. UTC 시각, 행 수, 외래 키와 다음 자동 증가 값을 검증한 후 트래픽을 전환한다. 기존 볼륨과 Flyway 이력은 재사용하지 않는다. |

### 홈페이지 공통 인증과 회원 승인

Google 로그인과 세션 처리는 `kr.haedal.website.auth`, 회원과 역할 관리는 `kr.haedal.website.user`가 담당한다. 프론트는 공통 `AuthProvider`와 `useAuth()`로 현재 계정을 공유한다.

1. 홈페이지 헤더에서 **로그인 → Google로 로그인**을 선택한다. 첫 로그인은 승인 대기 상태다.
2. 임원진 또는 최고 관리자가 **계정 → 회원 관리**(`/members`)에서 이름과 회원 ID를 확인한다. 동명이인은 가입자가 계정 창에서 확인한 회원 ID로 구분한다.
3. **승인 대기 → 회원 승인**을 선택한다. 다음 API 요청부터 기존 로그인 세션에 승인이 반영된다. 페이지를 새로고침하거나 브라우저 창에 다시 포커스하면 계정 표시도 갱신된다.
4. 최고 관리자는 **승인 완료 → 권한 관리**에서 전역 역할과 서비스별 역할을 저장한다.

홈페이지 회원 목록은 `GET /api/users`, 승인은 `POST /api/users/{userId}/approve`를 사용한다. 온달의 분반 운영진은 `GET /api/ondal/users`에서 승인된 명부와 분반 소속을 조회한다. 분반 배정이나 운영진 지정으로 홈페이지 계정이 승인되지는 않는다.

`GET /api/auth/me`에서 전역 역할은 `globalRole`, 서비스별 역할은 `serviceRoles`로 확인한다.

| 식별자 | 적용 범위 |
|---|---|
| ANONYMOUS | 세션 없음 또는 만료. 보호 API는 401과 함께 이 역할을 반환한다. |
| UNAPPROVED | 로그인 후 승인 대기. 내 정보 확인과 로그아웃 가능 |
| MEMBER | 승인된 부원. 분반 권한은 기존 소속과 교육운영진 지정에 따른다. |
| EXECUTIVE | 동아리 임원진. 부원 승인 및 온달 운영 가능 |
| SUPER_ADMIN | 전체 서비스 관리 및 역할 변경 가능 |
| SERVICE_ADMIN | 지정 서비스 운영과 기술 관리. 온달에서는 GitHub 문제 은행 연동 포함 |
| SERVICE_OPERATOR | 지정 서비스 운영. 온달에서는 분반, 공지, 문제, 태그 관리 가능 |

V14에서 기존 ADMIN은 EXECUTIVE로, MAINTAINER는 MEMBER와 온달 SERVICE_ADMIN으로 전환한다.
미승인 계정은 승인 전까지 역할을 부여할 수 없다.

최고 관리자는 `PUT /api/users/{userId}/roles`로 본인을 제외한 승인 회원의 역할 전체를 교체한다.
다음 요청은 해당 회원에게 온달 운영과 렌달 기술 관리 권한을 부여한다.

```json
{
  "globalRole": "MEMBER",
  "serviceRoles": {
    "ONDAL": "SERVICE_OPERATOR",
    "RENDAL": "SERVICE_ADMIN"
  }
}
```

서비스 키는 ONDAL, RENDAL, SCHEDULE, SECRETBOARD다. 서비스마다 한 역할을 지정한다.
누락한 서비스의 권한은 회수되며 빈 객체는 모든 서비스별 권한을 회수한다.
전역 역할과 분반 소속으로 주어진 권한은 별도로 적용한다. 현재 서비스별 API 검사는 온달에 구현되어 있다.

### 최초 최고 관리자 (부트스트랩)

- 운영에는 시더가 돌지 않음 - 관리자 1명을 수동 SQL로 지정 (docs 레포 `permissions.md` 4절). 이후 분반 생성·운영진 지정은 이 관리자가 화면에서 진행

1. 관리자가 될 Google 계정으로 로그인하고 본인의 계정 창에서 회원 ID를 확인한다. 표시 이름만으로 관리자를 고르지 않는다.
2. 운영자가 대상 회원 ID를 확인한 뒤 MySQL에서 아래 쿼리를 실행한다. 새 Google 계정은 승인 대기 상태로 생성되므로 역할과 상태를 함께 설정한다.

```sql
UPDATE users SET global_role = 'SUPER_ADMIN', status = 'ACTIVE'
WHERE login_id = '<본인 회원 ID>' AND google_sub IS NOT NULL;
```

3. 변경된 행이 한 건인지 확인하고 `/api/auth/me`에서 `SUPER_ADMIN`과 `ACTIVE`를 확인한다.

### 환경 변수 (.env)

| 키 | 필수 | 기본값(prod 프로필) | 설명 |
|---|---|---|---|
| `COMPOSE_FILE` | 권장 | - | `docker-compose.prod.yml` - `-f` 생략용 |
| `DB_PASSWORD` | 필수 | - | MySQL 비밀번호 - db·app 양쪽에 주입 |
| `CORS_ORIGINS` | 선택 | `https://www.knu-haedal-dev.com,https://oj.haedal-sos-man-in-the-mirror.com` | FE 오리진(Haedal + HOJ). 쉼표 구분, 공백 금지 |
| `HOJ_URL` | 선택 | `https://oj.<도메인>` | HOJ FE 주소 - `?app=hoj` 로 시작한 로그인의 복귀 주소 (키 이름은 hoj, 주소는 oj.) |
| `COOKIE_SAMESITE` | 선택 | `lax` | FE·API가 같은 등록 도메인이라 lax 가능. cross-site FE(*.pages.dev)일 때만 `none` |
| `COOKIE_SECURE` | 선택 | `true` | HTTPS 전제. http 직접 테스트 때만 `false` |
| `GOOGLE_CLIENT_ID` | 필수 | - | Google 웹 클라이언트 ID |
| `GOOGLE_CLIENT_SECRET` | 필수 | - | Google 클라이언트 보안 비밀번호 |
| `GOOGLE_REDIRECT_URI` | 선택 | `https://haedal-api.knu-haedal-dev.com/api/auth/callback` | Google에 등록한 승인된 리디렉션 URI |
| `FE_URL` | 선택 | `https://www.knu-haedal-dev.com` | 로그인 후 복귀·실패 안내(`/login?error=`) 주소의 밑동 |
| `PROBLEM_BANK_GITHUB_TOKEN` | 선택 | - | 문제 은행 레포(비공개 `haedal-problems`)를 읽는 GitHub fine-grained PAT - 있으면 HOJ 관리자 화면 "깃허브에서 가져오기" 활성. 만드는 법: GitHub Settings > Developer settings > Fine-grained tokens > Generate → Repository access "Only select repositories" 에 haedal-problems → Permissions "Contents: Read-only" (그 외 없음) → 만료 1년. 비면 파일 업로드만 가능 |
| `PROBLEM_BANK_REPO` | 선택 | `KNU-HAEDAL-Website-v3/haedal-problems` | 가져올 레포 (소유자/이름) |
| `PROBLEM_BANK_REF` | 선택 | `main` | 가져올 브랜치·태그 |

### 주의

- `docker compose down -v`는 DB·업로드 볼륨을 모두 지움 - DB만 초기화하려면 `sudo docker compose down && sudo docker volume rm <프로젝트>_haedal-mysql-data` (이름은 `sudo docker volume ls`로 확인)
- 세션은 인메모리 - 재배포마다 전원 로그아웃 (docs 결정 5에서 감수)

## 인증

- `GET /api/auth/login?returnTo=/schedule`에서 Google 계정 선택을 시작한다. `GET /api/auth/callback`에서 서버가 PKCE로 코드를 교환하고 서명·발급자·대상·만료·nonce를 검증한다. 실패하면 프론트 `/login?error=...`로 돌아간다.
- Google의 `sub`를 `users.google_sub`에 저장한다. 기존 행은 보존하고 이름이나 ID로 연결하지 않는다. 첫 로그인 시 내부 회원 ID를 생성하고 MEMBER·PENDING으로 등록한다. 재로그인하면 이름과 사진을 동기화하고 권한을 유지한다.
- 브라우저에는 세션 쿠키를 발급한다. `POST /api/auth/logout`은 해달 세션만 종료한다. Google 토큰과 비밀번호는 저장하지 않는다.
- 테스트는 가짜 OIDC 제공자와 MySQL을 사용한다. 실제 Google 키가 필요 없다.

## 규칙

- `main` 직접 push 금지 - 모든 변경은 PR로 (승인 1명 필수, 팀원 합류 후 적용)
- API 계약(요청/응답) 변경 PR: 본문에 **[API 변경]** 명시 + 프론트에 공유
- 새 API: Cohort 수직 슬라이스 패턴 그대로 복제해 작성 - 규약: docs 레포 `docs/guide/design.md` 4절
- 도메인 패키지 내부: 계층별 하위 패키지로 분리 - `<도메인>/controller`, `service`, `repository`, `entity`, `dto` (예: `cohort/`, `enrollment/` 참고)
- `/api/**` 의 모든 핸들러: `@LoginOnly` / `@AdminOnly` / `@CohortRole` 중 하나 필수 - 누락 시 부팅 실패 (`AuthorizationMappingValidator`)
- 분반 스코프 리소스: 항상 `/api/cohorts/{cohortId}/...` 하위에 배치, 하위 id 는 서비스에서 `findByIdAndCohortId` 로 조회
- 스키마 변경: 엔티티 수정 + `V{n}__{설명}.sql` 추가를 같은 PR에서 - 적용된 마이그레이션 파일은 수정 금지, 제약 이름은 docs 레포 `db/schema.md` 를 따른다

## 옹달샘과 일정 API

두 서비스는 승인된 회원의 로그인 세션을 사용한다. 요청 본문은 JSON이며 등록 성공 시 201과 생성된 데이터를, 삭제 성공 시 204를 반환한다.

### 옹달샘

- `GET /api/secretboard/?category=질문&page_size=20`은 최신순으로 `{results, next}`를 반환한다. 분류를 생략하면 전체를 조회한다. 페이지 크기는 1~100이며 다음 페이지는 `next`의 커서를 사용한다. 마지막 페이지의 `next`는 null이다.
- `POST /api/secretboard/`는 `{"category":"자유","title":"제목","body":"내용"}`을 받는다. 분류는 자유·제안·질문, 제목은 80자, 본문은 1000자까지다.
- `GET /api/secretboard/{id}`로 글을 조회한다. 목록과 상세 모두 댓글 수와 작성 시각을 포함한다.
- `GET /api/secretboard/{id}/comments/`는 댓글을 등록 순서대로 반환한다. 같은 경로에 `POST`로 `{"body":"댓글"}`을 보내 등록한다. 최대 500자다.
- 게시글과 댓글에 작성자 식별자를 저장하지 않는다. SECRETBOARD 운영 권한이 있는 사용자만 `DELETE /api/secretboard/{id}` 또는 `DELETE /api/secretboard/{id}/comments/{commentId}`를 사용할 수 있다. 글을 삭제하면 댓글도 삭제된다.

### 일정

- `GET /api/schedules?from=2026-12-01&to=2026-12-31`은 양 끝 날짜를 포함해 하루라도 겹치는 일정을 반환한다. 각 경계는 생략할 수 있다. `GET /api/schedules/{id}`로 한 건을 조회한다.
- `POST /api/schedules`로 등록하고 `PUT /api/schedules/{id}`로 전체 내용을 교체한다. 예시는 아래와 같다.

```json
{"title":"정기 모임","category":"club","date":"2026-12-09","start":"18:00","end":"19:30"}
```

- 필수 필드는 title(120자 이내), category(track, camp, club, school, social), date다. 마지막 날 through, 시각 start와 end(HH:mm), 설명 description(5000자 이내)은 선택 사항이다. 종료 시각에는 시작 시각이 필요하다.
- 작성자는 로그인한 회원으로 고정한다. 작성자와 SCHEDULE 운영 권한이 있는 사용자만 수정하거나 `DELETE /api/schedules/{id}`로 삭제할 수 있다. 응답의 editable은 현재 사용자의 편집 가능 여부다.
