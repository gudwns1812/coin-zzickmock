# Local Infra Stack

이 문서는 로컬에서 `coin-zzickmock` 백엔드 런타임과 관측성 스택을 함께 띄우는 기준을 설명한다.
운영 배포 절차가 아니라 개발자 로컬 확인용 환경이다.

## Included Services

- `mysql`: backend 운영 DB 기본값과 같은 MySQL 계열 로컬 DB
- `redis`: cache, leaderboard, realtime support용 Redis
- `backend`: Spring Boot API, SSE, actuator/prometheus endpoint
- `nginx`: 외부 진입 reverse proxy
- `prometheus`: backend, nginx, Redis, Loki, Grafana metric scrape
- `grafana`: Prometheus와 Loki datasource, backend overview dashboard
- `loki`: 로컬 로그 저장소
- `promtail`: Docker container log 수집
- `nginx-exporter`, `redis-exporter`, `node-exporter`: proxy/cache/host infra metrics

## Commands

루트에서 실행한다.

```bash
docker compose up --build
```

백그라운드 실행:

```bash
docker compose up --build -d
```

로컬 Compose는 backend Dockerfile의 `source-runtime` target을 사용하므로 Docker build 안에서 JAR를 만든다.
CI/CD 운영 이미지 발행 경로는 `jar-runtime` target을 사용해 GitHub Actions에서 만든 JAR만 이미지에 복사한다.

정리:

```bash
docker compose down
```

볼륨까지 삭제:

```bash
docker compose down -v
```

## Local URLs

- Backend health via Nginx public-route smoke: `http://localhost/actuator/health`
- Backend metrics direct scrape path inside Compose: `backend:8080/actuator/prometheus` from Prometheus, not `/actuator/prometheus` through Nginx
- Prometheus: `http://localhost:9090`
- Grafana via Nginx: `http://localhost/grafana/`
- Grafana direct local port: `http://localhost:3001/grafana/`
- Loki API: `http://localhost:3100`

Grafana local default account:

- user: `admin`
- password: `admin`

로컬 기본값을 바꿔야 하면 `infra/local.env.example`을 참고해서 루트 `.env`를 만든다.
실제 운영 비밀값은 문서나 샘플 파일에 넣지 않는다.

## Routing

Nginx는 `/api/futures/**`와 `/actuator/health`를 backend로 보내고, `/grafana/`를 Grafana로 보낸다.
프론트엔드 운영 배포는 Vercel이 담당하므로 이 Compose 스택에서 `/`는 제공하지 않는다.
`/actuator/prometheus`는 외부 Nginx 경로로 노출하지 않고 Prometheus가 Compose 내부 네트워크에서 `backend:8080`으로 직접 scrape한다. 운영 split topology에서도 같은 원칙으로 infra Prometheus가 backend private endpoint를 직접 scrape한다.
로컬 compose는 인증서가 필요한 운영 Nginx 설정 대신 `infra/nginx/nginx.local.conf`의 HTTP-only 설정을 사용한다.

SSE가 끊기지 않도록 backend API proxy는 buffering을 끄고 긴 read timeout을 사용한다.

## Observability

Prometheus 설정:

- `infra/prometheus/prometheus.yml`
- `infra/prometheus/alerts.yml`

Grafana provisioning:

- `infra/grafana/provisioning/datasources/datasources.yml`
- `infra/grafana/provisioning/dashboards/dashboards.yml`
- `infra/grafana/dashboards/backend-overview.json`
- `infra/grafana/dashboards/system-overview.json`

Host CPU and memory:

- `node-exporter` exposes host-level CPU, memory, filesystem, and network metrics to Prometheus.
- On Linux production hosts this represents the EC2/host machine. On Docker Desktop local environments this can represent the Docker VM rather than the physical laptop.
- Container-by-container CPU or memory breakdown is a separate signal and needs cAdvisor or Docker engine metrics; the default dashboard here tracks host saturation only.
- `Coin Zzickmock System Overview` must work in both topologies:
  - local colocated stack: `coin-zzickmock-node`
  - split production stack: `coin-zzickmock-backend-node` and `coin-zzickmock-infra-node`
  Dashboard PromQL for host panels should therefore match all three node-exporter jobs instead of assuming the local-only job name.
- The dashboard should expose host-selection variables (`Host role`, `Host instance`) so operators can isolate backend host, infra host, or a single node instead of reading every host series in one combined view.

Loki/Promtail 설정:

- `infra/loki/loki.yml`
- `infra/promtail/promtail.yml`

Prometheus label과 Loki label은 `docs/operations/observability.md`의 낮은 카디널리티 기준을 따른다.
회원 ID, 주문 ID, request ID, raw query string, email, phone number, token 원문은 metric label로 넣지 않는다.
Promtail은 compose 전체 컨테이너 로그를 수집하지만, `application=coin-zzickmock` Loki label은 backend 컨테이너에만 붙인다.
Grafana의 backend 로그 패널은 Loki/Grafana/Promtail 자체 로그가 query 문자열 때문에 다시 잡히지 않도록 backend stream만 조회한다.

## Verification

컨테이너가 떠 있는 상태에서 최소 확인:

```bash
docker compose ps
curl -fsS http://localhost/actuator/health
# /actuator/prometheus is intentionally not exposed through Nginx; verify it from Prometheus/container network when needed.
curl -fsS http://localhost:9090/-/ready
curl -fsS http://localhost:3100/ready
```

Grafana에서는 `Coin Zzickmock Backend Overview`와 `Coin Zzickmock System Overview` dashboard가 자동으로 provision되어야 한다.
