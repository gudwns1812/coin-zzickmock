# 옛 백엔드

옛 구조(`core`, `app`, `push-app`, `storage`, `stream`, `external`)의 설명이다. 새 코드에는 `docs/rules`와 `docs/domain`을 따른다.

## Backend Modules

```text
backend/
  domain/     hexagonal 전환용 새 도메인 모델. 아직 다른 모듈과 연결하지 않는다
  core/       business core: common contracts, provider contracts, feature domain/application
  app/        executable Spring Boot app: boot, web/job adapters, assembly and configuration
  push-app/   executable Spring Boot push server: Redis Stream consumer and SSE fan-out only
  storage/    persistence leaf adapter: JPA, QueryDSL, Flyway, DB resources
  stream/     realtime leaf adapter: SSE delivery and stream runtime
  external/   external leaf adapter: Bitget and provider connector implementations
```

`domain`, `core`, `app`, `push-app`, `storage`, `stream`, `external`은 Gradle module 이름이다.
Java top-level package 이름으로 쓰지 않는다.

## Read Order

### Backend 공통 구조, module boundary, lint

1. [docs/legacy/backend/README.md](backend/README.md)
2. [docs/legacy/backend/architecture/foundations.md](backend/architecture/foundations.md)
3. [docs/legacy/backend/architecture/package-and-wiring.md](backend/architecture/package-and-wiring.md)
4. [docs/legacy/backend/architecture/testing-and-architecture-lint.md](backend/architecture/testing-and-architecture-lint.md)

### `core`: domain, application, provider contracts

1. [docs/legacy/backend/core/README.md](backend/core/README.md)
2. [docs/legacy/backend/core/domain-modeling-rules.md](backend/core/domain-modeling-rules.md)
3. [docs/legacy/backend/core/application-and-providers.md](backend/core/application-and-providers.md)

거래 계산은 특히 [docs/legacy/coin-futures-simulation-rules.md](coin-futures-simulation-rules.md)를 본다.

### `app`: executable app, web/job adapters, runtime assembly

1. [docs/legacy/backend/app/README.md](backend/app/README.md)
2. [docs/legacy/backend/app/assembly-and-runtime.md](backend/app/assembly-and-runtime.md)
3. [docs/legacy/backend/app/web-and-job-adapters.md](backend/app/web-and-job-adapters.md)

### `push-app`: executable push server, Redis Stream relay

1. [docs/legacy/backend/push-app/README.md](backend/push-app/README.md)
2. [docs/legacy/backend/push-app/push-server-runtime.md](backend/push-app/push-server-runtime.md)

### `storage`: DB, persistence, schema

1. [docs/legacy/backend/storage/README.md](backend/storage/README.md)
2. [docs/legacy/backend/storage/persistence-rules.md](backend/storage/persistence-rules.md)
3. [docs/legacy/backend/storage/schema-and-migration.md](backend/storage/schema-and-migration.md)
4. [docs/reference/db-schema.md](../reference/db-schema.md)

### `stream`: SSE/realtime delivery

1. [docs/legacy/backend/stream/README.md](backend/stream/README.md)
2. [docs/legacy/backend/stream/realtime-delivery-rules.md](backend/stream/realtime-delivery-rules.md)

### `external`: external adapters, Bitget

1. [docs/legacy/backend/external/README.md](backend/external/README.md)
2. [docs/legacy/backend/external/external-integration-rules.md](backend/external/external-integration-rules.md)
3. [docs/legacy/backend/external/bitget-reference-map.md](backend/external/bitget-reference-map.md)

### 클린 코드, 네이밍, 예외

- [docs/legacy/backend/code-quality/clean-code-responsibility.md](backend/code-quality/clean-code-responsibility.md)
- [docs/legacy/backend/code-quality/technical-naming-rules.md](backend/code-quality/technical-naming-rules.md)
- [docs/legacy/backend/errors/exception-rules.md](backend/errors/exception-rules.md)

## Non-negotiables

- 문서와 다른 동작을 만들면 같은 작업에서 governing document를 갱신한다.
- Backend 공통 규칙은 `backend/docs`, module-specific 규칙은 `backend/<module>/docs`가 원문이다.
- 기능은 `feature/<feature-name>` 아래에서 수직으로 자른다.
- 레이어는 `web`, `job`, `application`, `domain`, `infrastructure`로 고정한다.
- executable Spring Boot module은 사용자 요청/API/DB 쓰기를 소유하는 `app`과 Redis Stream-backed SSE relay만 소유하는 `push-app`으로 제한한다.
- `core`는 business core이고 backend project dependency를 갖지 않는다.
- `stream`, `storage`, `external`은 leaf adapter이며 backend project module 중 `core`에만 의존한다.
- `app`의 leaf adapter concrete import는 configuration/assembly/config 경계에만 둔다.
- `push-app`은 `core`와 `stream`만 의존하고 DB/JPA/Flyway/external provider module을 의존하지 않는다.
- DB 변경은 `backend/storage/src/main/resources/db/migration` 아래 새 Flyway migration과 [docs/reference/db-schema.md](../reference/db-schema.md) 갱신을 함께 수행한다.
- 비즈니스/도메인 실패는 `CoreException`과 구조화된 error type으로 표현한다.

## Verification

문서만 바꾼 경우:

```bash
rtk git diff --check
```

Backend source, Gradle, lint, runtime wiring을 바꾼 경우:

```bash
cd backend
./gradlew architectureLint --console=plain
./gradlew check --console=plain
./gradlew :app:bootJar :push-app:bootJar --console=plain
```
