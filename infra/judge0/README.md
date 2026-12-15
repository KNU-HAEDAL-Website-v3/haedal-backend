# infra/judge0 - 채점 엔진(Judge0 CE 1.13.1) 배치 파일

> 설계·조사·절차의 원본은 docs 레포 [judge/infra.md](https://github.com/KNU-HAEDAL-Website-v3/haedal-docs/blob/main/docs/judge/infra.md). 이 폴더 = 서버에 올릴 파일의 단일 원천

## 파일

| 파일 | 용도 |
|---|---|
| `docker-compose.yml` | 서버와 워커 공용 이미지, 전용 MySQL 8.4, Redis, 이관 도구 |
| `judge0.conf.example` | 우리 설정값 - 복사해 `judge0.conf` 로 만들고 비밀값 3개(`AUTHN_TOKEN`, `REDIS_PASSWORD`, `MYSQL_PASSWORD`)와 `SECRET_KEY_BASE` 채움 |
| `judge0.conf` | **gitignore** - 서버(VM)에만 존재 |

## MySQL 구성

Judge0 CE 1.13.1의 [Rails 설정](https://github.com/judge0/judge0/blob/v1.13.1/config/database.yml)과 [의존성](https://github.com/judge0/judge0/blob/v1.13.1/Gemfile)은 PostgreSQL 전용이다. `mysql/Dockerfile`로 amd64 환경에서 `haedal-judge0-mysql:1.13.1`을 빌드한다. BuildKit의 `ADD --checksum`을 사용한다. 서버와 워커는 이 이미지를 공유한다. `mysql/patch.rb`가 Rails 드라이버, 긴 소스·출력 저장 용량, 소수점 시간 정밀도, 통계 SQL과 시작 스크립트를 조정한다.

채점 DB는 백엔드와 분리한다. 내부 주소는 `db:3306`, DB·사용자는 `judge0`, 전용 볼륨은 `mysql-data`다. 서버는 MySQL 준비 후 마이그레이션과 언어 초기화를 수행한다. 워커는 서버가 2358 포트를 연 뒤 시작한다.

## 기존 Judge0 1.13.1에서 이관

1. 제출 접수를 중지하고 대기·실행 중인 작업이 모두 끝났는지 확인한다. 기존 VM에서 **이전 Compose와 설정 파일을 교체하기 전** 아래 명령을 실행한다. 내보낸 파일에는 사용자 코드가 들어 있으므로 접근 권한을 제한한다. 새 `mysql/` 폴더만 미리 전송한다.

```bash
umask 077
docker compose stop workers server
docker compose exec -T db sh -c 'pg_dump -Fc -U "$POSTGRES_USER" "$POSTGRES_DB"' > judge0-backup.dump &&
docker compose exec -T db sh -c 'psql -XqAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < mysql/export.sql > judge0-history.jsonl
```

2. 두 명령의 성공과 백업을 확인한다. 이전 Compose와 설정을 별도로 보관하고 `docker compose down`으로 종료한다. 볼륨은 보존한다. 새 Compose와 예시 설정을 적용하고 기존 인증 토큰과 Redis 비밀번호, SECRET_KEY_BASE를 유지한다. MySQL 비밀번호는 새로 생성한다.
3. 동일한 프로젝트 디렉토리에서 다음을 실행한다. 서버 포트로 유입되는 외부 요청은 검증이 끝날 때까지 차단한다.

```bash
docker compose build server
docker compose up -d --wait server
docker compose run --rm -T migration < judge0-history.jsonl
```

4. 도구는 빈 대상에서만 동작하며 `clients`, `submissions`의 ID와 토큰을 유지한다. 언어는 동일 버전의 기본 목록을 사용한다. 별도 추가한 언어가 있으면 해당 ID를 먼저 대조한다. 대기 중인 제출, 열 불일치, 행 수 불일치가 있으면 트랜잭션을 취소한다. 출력 건수를 파일 첫 줄과 비교하고 기존 토큰의 조회 결과를 확인한다. 이후 `docker compose up -d --wait`로 워커를 시작하고 테스트 제출을 확인한 후 접수를 재개한다.
5. 접수 재개 전 복구하려면 새 스택을 종료하고 이전 Compose와 설정 파일을 복원해 같은 프로젝트 이름으로 시작한다. `down -v`는 사용하지 않는다.

별도 테스트 환경에서는 서버만 기동한 후 아래 검사를 실행한다. 긴 코드와 실행 시간, 통계 응답을 검사하고 테스트 제출을 롤백한다.

```bash
docker compose exec -T server bash -c 'source ./scripts/load-config && rails runner /api/mysql/smoke.rb'
```

## 어디서 도는가 - 해달 서버 VM 안 (2026-09-14 조사)

- 호스트(Ubuntu 26.04, 커널 7.0, systemd 259)는 cgroup v2 전용이고 커널에 legacy memory cgroup(`CONFIG_MEMCG_V1`)이 없다 → Judge0 1.13.1(isolate 1.8.1, cgroup v1 필수)은 **호스트에서 못 돈다**
- 그래서 multipass 로 Ubuntu 22.04 VM(2 vCPU · 2GB · 25GB)을 만들고 그 안에서 이 compose 를 띄운다. 절차는 infra.md 4절 - 요약:

```bash
# 호스트 (sudo)
sudo snap install multipass
multipass launch 22.04 --name judge0 --cpus 2 --memory 2G --disk 25G
multipass transfer docker-compose.yml judge0.conf.example judge0:/home/ubuntu/
multipass transfer --recursive mysql judge0:/home/ubuntu/
multipass shell judge0

# VM 안
curl -fsSL https://get.docker.com | sudo sh && sudo usermod -aG docker ubuntu
sudo sed -i 's/^GRUB_CMDLINE_LINUX=""/GRUB_CMDLINE_LINUX="systemd.unified_cgroup_hierarchy=0"/' /etc/default/grub
sudo update-grub && sudo reboot
# (재접속) stat -fc %T /sys/fs/cgroup/  → tmpfs 이면 cgroup v1
cd ~ && cp judge0.conf.example judge0.conf && nano judge0.conf   # <...> 채움
docker compose build server
docker compose up -d --wait
docker compose logs -f server   # "Listening on http://0.0.0.0:2358"
```

- 확인·스모크·BE 연결(`.env` 의 `JUDGE0_URL`, `JUDGE0_TOKEN`, `HAEDAL_JUDGE_ENGINE=judge0`)은 infra.md 3~6절

## 호스트에서 바로 띄우면 안 되는 이유 (기록)

- `docker compose up` 은 되지만 모든 제출이 `Internal Error`(13) - workers 로그에 `Failed to create control group /sys/fs/cgroup/memory/box-0/`
- GRUB `systemd.unified_cgroup_hierarchy=0` 도 무효 - systemd 259 는 v1 모드가 없고 커널에 memory v1 컨트롤러가 없음
- upstream 의 cgroup v2 대응(PR judge0/judge0#599, isolate 2.6)이 릴리스되면 VM 을 걷고 이 compose 를 호스트로 옮긴다 - 파일 위치는 그대로
