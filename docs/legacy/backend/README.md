# 옛 백엔드 상세 문서

옛 구조(`core`, `app`, `push-app`, `storage`, `stream`, `external`)의 설명이다. 새 코드에는 `docs/rules`와 `docs/domain`을 따른다.

## Backend-wide Canonical Documents

### Architecture

- [architecture/foundations.md](architecture/foundations.md)
  Backend target structure, fixed layers, module boundary, and reading guide.
- [architecture/package-and-wiring.md](architecture/package-and-wiring.md)
  Java package shape, concrete-class-first rule, Spring wiring boundary, shared web/runtime mechanisms.
- [architecture/testing-and-architecture-lint.md](architecture/testing-and-architecture-lint.md)
  Backend test layering, `architectureLint` contract, and lint ratchet.


### Code Quality

- [code-quality/clean-code-responsibility.md](code-quality/clean-code-responsibility.md)
  Backend-wide class/method responsibility and clean-code checklists.
- [code-quality/technical-naming-rules.md](code-quality/technical-naming-rules.md)
  Backend naming rules that prevent technology details from leaking into names.

### Errors

- [errors/exception-rules.md](errors/exception-rules.md)
  `CoreException`, `ErrorCode`, exception translation, and HTTP error response rules.

## Module Canonical Documents

- [docs/legacy/backend/core/README.md](core/README.md)
  Business core, domain modeling, application/provider contracts.
- [docs/legacy/backend/app/README.md](app/README.md)
  Executable app, boot/config/assembly, web/job adapters, runtime artifact verification.
- [docs/legacy/backend/push-app/README.md](push-app/README.md)
  Executable push server, Redis Stream consumer group, SSE fan-out, and relay telemetry.
- [docs/legacy/backend/storage/README.md](storage/README.md)
  Persistence boundary, JPA/QueryDSL/Flyway, schema/migration workflow.
- [docs/legacy/backend/stream/README.md](stream/README.md)
  SSE/realtime delivery, subscription lifecycle, stream telemetry.
- [docs/legacy/backend/external/README.md](external/README.md)
  External connector boundary, Bitget isolation, reconnect/runtime and failure translation.
