# Backend Testing And Architecture Lint

## Purpose

이 문서는 백엔드 테스트 레이어 기준과 `architectureLint` 계약을 설명한다.
구조 규칙을 어떤 테스트로 고정하는지, Gradle 검증에서 무엇이 실패해야 하는지, lint 로그를 어떻게 읽어 다음 수정 루프로 연결하는지를 여기서 본다.

먼저 읽어야 하는 문서:

- [README.md](/Users/hj.park/projects/coin-zzickmock/backend/docs/README.md)
- [01-architecture-foundations.md](/Users/hj.park/projects/coin-zzickmock/backend/docs/architecture/foundations.md)

## Test Rule

테스트도 레이어 경계를 반영해야 한다.

- domain: 빠른 단위 테스트
- application: 유스케이스 테스트, provider/필요한 계약 fake 사용
- infrastructure: repository/connector 통합 테스트
- web: controller/SSE delivery slice 또는 통합 테스트
- job: trigger가 application service/coordinator만 호출하는지 확인하는 얇은 단위 테스트

중요:

- application 테스트는 `Providers` fake로 인증/플래그/텔레메트리 조건을 통제할 수 있어야 한다.
- 테스트 더블이 필요하다는 이유만으로 production 인터페이스를 먼저 만들지 않는다.
- 외부 시스템 통합 테스트는 실제 SDK 호출보다 adapter 계약 검증에 집중한다.
- Redis ZSET 같은 파생 읽기 모델은 서비스가 기대하는 rank score, fallback, 관측 계약을 테스트로 고정한다. 특히 DB fallback의 내 순위가 tie-break 없이 "나보다 score가 높은 멤버 수 + 1"로 계산되는지, 잘못된 limit이 전체 Redis range 조회로 이어지지 않는지, 누락된 hash가 조용히 부분 응답으로 노출되지 않는지 검증한다.
- DB가 필요한 테스트는 기본적으로 인메모리 `H2`를 사용한다.
- 행 락, 갭 락, 데드락, REPEATABLE READ 스냅샷처럼 InnoDB 동작에 기대는 테스트는 `@MySqlIntegrationTest`를 붙여 Testcontainers MySQL 8.4에서 돌린다. H2(`MODE=MySQL`)는 이 동작을 재현하지 못한다.
  - 컨테이너는 JVM당 하나를 띄워 여러 스프링 컨텍스트가 같이 쓴다. 테스트 데이터는 서로 겹치지 않는 id로 만든다.
  - 컨테이너의 `innodb_lock_wait_timeout`은 5초다. 락 대기가 끝나지 않는 테스트를 50초씩 기다리지 않기 위해서다.
  - `./gradlew check`와 `integrationTest`는 Docker가 떠 있어야 한다. Docker가 없으면 건너뛰지 않고 실패한다.
- 테스트용 DDL/쿼리는 가능하면 MySQL과 의미 차이가 나지 않게 유지하고, 차이가 생기면 그 이유를 테스트 코드나 설정에서 드러낸다.

## Test Strength

추가하거나 수정한 단위 테스트는 PIT 변이 테스트로 결함 검출력을 확인한다. 실행 방법과 대상 규칙은 [scripts/mutation/README.md](../../../scripts/mutation/README.md)가 원문이다.

- 넓은 입력에서 항상 참인 도메인 규칙은 jqwik 속성 기반 테스트로 쓰고 `<대상 클래스>PropertyTest`에 둔다.
- 기대값은 구현이 아니라 제품 명세에서 가져온다.
- 점수 하한은 두지 않는다. 남은 변이는 동치인지, 빠진 규칙인지 이유를 밝힌다.
- `mutationTest`는 `check`에 포함하지 않는다.

## Architecture Lint Contract

백엔드에는 테스트 외에 프로젝트 전용 아키텍처 린트를 둔다.

- Gradle task: `./gradlew architectureLint`
- 통합 검증: `./gradlew check`
- 리포트 경로: `backend/build/reports/architecture-lint/violations.jsonl`
- 스캔 범위: `domain`을 뺀 모든 backend subproject의 `src/main/java`. `domain`은 [hexagonal.md](hexagonal.md)의 규칙을 따르며 자기 모듈의 `HexagonalArchitectureTest`가 검사한다
- backend module set: `app`, `push-app`, `core`, `stream`, `storage`, `external`
- business core module set: `core`
- leaf adapter module set: `stream`, `storage`, `external`

이 린터는 일반 스타일 린터가 아니라 구조 린터다.

- 루트 패키지에는 `*Application`만 허용하고, 최상위 하위 패키지는 `common`, `providers`, `feature`만 허용
- `support`, `core`, `extern`, `storage` 같은 레거시 광역 패키지 금지
- `feature.<name>.<layer>` 또는 `feature.<name>.<capability>.<layer>` 구조 강제
- 최종 feature layer는 `web`, `job`, `application`, `domain`, `infrastructure`로 고정
- `api` Java package는 금지하고 HTTP/SSE delivery는 `web` package 아래에 둠
- `domain` 레이어의 Spring/JPA 의존 금지
- `application` 레이어의 SecurityContext 직접 접근 금지
- `web` 레이어의 persistence/infrastructure import 직접 의존 금지
- feature scheduler/startup/background trigger는 `job` package 아래에 둠
- `job` 레이어의 persistence/entity/provider infrastructure/feature infrastructure/HTTP/SSE 직접 의존 금지
- `infrastructure` 레이어의 inbound web delivery와 feature job runtime 소유 금지
- 운영 인터페이스 `default` 메서드 금지
- `providers` package의 feature infrastructure import 금지
- member withdrawal path의 cross-feature infrastructure import 금지
- auth/member/profile 경로의 member credential lookup은 `findActive*` 또는 의도가 드러나는 `IncludingWithdrawn`/`ForAudit` method만 허용
- `application/service`가 다른 `application/service`를 직접 참조하는 구조 금지
- `core`의 backend project dependency 금지(`MODULE_CORE_NO_PROJECT_DEPENDENCY`)
- `domain` module에 대한 다른 module의 의존 금지. 연결할 준비가 될 때까지 유지(`MODULE_HEXAGONAL_NOT_WIRED_YET`)
- leaf adapter modules의 backend project dependency는 `core`만 허용(`MODULE_LEAF_DEPENDS_ONLY_ON_CORE`)
- executable module은 `app`과 `push-app`만 허용하고, `push-app` project dependency는 `core`와 `stream`만 허용(`MODULE_EXECUTABLE_RUNTIME_BOUNDARY`, `MODULE_PUSH_APP_DEPENDENCY_BOUNDARY`)
- `app`의 leaf adapter concrete import는 configuration/assembly/config package에서만 허용(`APP_LEAF_IMPORTS_CONFIGURATION_ONLY`)
- `app` `web`/`job`은 core use case와 application DTO/query/result contract만 직접 호출(`APP_WEB_JOB_CORE_ONLY`)
- `app` application/domain residue는 `filePath`, `reason`, `ownerPhase`, `targetRemovalPhase`가 있는 allowlist로 추적(`APP_FEATURE_APPLICATION_DOMAIN_RESIDUE_ALLOWLIST`)
- feature `application/command`, `application/result`, `application/realtime` package는 migration residue 재도입으로 간주해 `APPLICATION_CONTEXT_PACKAGE_RESIDUE_FORBIDDEN` 규칙으로 차단
- allowlist entry가 없는 파일을 가리키거나, import owner module과 다른 `sourceModule`을 기록하면 실패
- 같은 Java package라서 import 없이 쓰인 `app` -> leaf adapter simple-name 참조도 `APP_LEAF_IMPORTS_CONFIGURATION_ONLY` 또는 `APP_WEB_JOB_CORE_ONLY`로 실패

### Lint Ratchet

Core split ratchet은 기존 `web/job` ratchet과 같은 원칙을 따른다. 첫 slice는 기존 app application/domain residue를 구조화 allowlist로 기록할 수 있지만, 새 residue는 실패한다. feature 영역을 만지는 slice는 해당 영역의 residue count를 줄이거나 allowlist 제거 근거를 남겨야 한다.

`web/job` migration은 한 번에 모든 rule을 fail로 켜지 않는다.
`architectureLint`는 아래 순서로 강화한다.

1. Inventory report: old `api`, misplaced trigger, web-owned class, config split 후보를 `architecture_advisory`로 출력하고 fail하지 않는다.
2. Advisory warning: 새 규칙 위반을 계속 report하되 migration 중 CI를 막지 않는다.
3. Slice-specific fail: 해당 PR이 소유한 위반만 fail로 전환한다.
4. Final strict: `api` layer와 inbound-infrastructure drift를 금지한다.

PR-1에서 시작한 advisory rule:

- `WEB_OWNS_HTTP_DELIVERY_ADVISORY`

`FEATURE_API_LAYER_MIGRATION_TARGET` advisory는 PR-2 package migration 이후 `FEATURE_LAYER_REQUIRED` 실패 조건으로 흡수되었다.
`JOB_OWNS_BACKGROUND_TRIGGERS_ADVISORY` advisory는 PR-3 trigger extraction 이후 `JOB_OWNS_BACKGROUND_TRIGGERS` 실패 조건으로 흡수되었다.
`INFRASTRUCTURE_CONFIG_SPLIT_ADVISORY` advisory는 PR-4 config split 이후 `INFRASTRUCTURE_NO_INBOUND_DELIVERY` 실패 조건으로 흡수되었다.
PR-5부터 `WEB_NO_INFRASTRUCTURE_IMPORTS`와 `PROVIDERS_NO_FEATURE_INFRASTRUCTURE_IMPORTS`가 auth/provider boundary 회귀를 막는다.
PR-6부터 `CROSS_FEATURE_INFRASTRUCTURE_IMPORTS`가 member withdrawal cleaner 회귀를 막고, `ACTIVE_MEMBER_LOOKUP_GUARD`가 auth/member/profile active-only 조회 convention을 막는다.
PR-7부터 `CROSS_FEATURE_INFRASTRUCTURE_IMPORTS`는 전체 feature infrastructure에 적용되고, leaderboard는 dedicated projection query로 account/member table coupling을 repository 내부 SQL로만 가진다.
이 advisory는 `violations`에 포함되지 않으며 `architectureLint` 성공 여부를 바꾸지 않는다.
후속 PR에서 같은 개념의 strict rule을 켤 때는 해당 PR이 현재 위반도 함께 제거해야 한다.

로그 출력 규칙:

- stdout에도 JSON line으로 출력한다.
- 같은 내용을 `violations.jsonl`에도 남긴다.
- 각 violation/advisory 레코드는 `tool`, `event`, `rule`, `file`, `line`, `message`, `suggestedFix`를 가진다.

권장 조회 예:

- `rg '"event":"architecture_violation"' backend/build/reports/architecture-lint/violations.jsonl`
- `rg '"event":"architecture_advisory"' backend/build/reports/architecture-lint/violations.jsonl`
- `rg '"rule":"DOMAIN_FRAMEWORK_FREE"' backend/build/reports/architecture-lint/violations.jsonl`
- `rg '"rule":"INTERFACE_DEFAULT_METHOD_FORBIDDEN"' backend/build/reports/architecture-lint/violations.jsonl`

즉, 루프는 아래처럼 동작한다.

1. `./gradlew architectureLint --console=plain`
2. JSONL violation 확인
3. `message`와 `suggestedFix`를 다음 수정 입력으로 사용
4. 수정 후 다시 lint 실행

## Related Documents

- [AGENTS.md](/Users/hj.park/projects/coin-zzickmock/AGENTS.md)
- [.github/workflows/ci.yml](/Users/hj.park/projects/coin-zzickmock/.github/workflows/ci.yml)
- [02-package-and-wiring.md](/Users/hj.park/projects/coin-zzickmock/backend/docs/architecture/package-and-wiring.md)
- [03-application-and-providers.md](/Users/hj.park/projects/coin-zzickmock/backend/core/docs/application-and-providers.md)
- [04-domain-modeling-rules.md](/Users/hj.park/projects/coin-zzickmock/backend/core/docs/domain-modeling-rules.md)
- [06-persistence-rules.md](/Users/hj.park/projects/coin-zzickmock/backend/storage/docs/persistence-rules.md)
- [08-external-integration-rules.md](/Users/hj.park/projects/coin-zzickmock/backend/external/docs/external-integration-rules.md)
- [09-exception-rules.md](/Users/hj.park/projects/coin-zzickmock/backend/docs/errors/exception-rules.md)
- [10-technical-naming-rules.md](/Users/hj.park/projects/coin-zzickmock/backend/docs/code-quality/technical-naming-rules.md)
