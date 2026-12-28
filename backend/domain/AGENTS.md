# Domain AGENTS.md

`backend/domain/`은 헥사고날 구조로 새로 만드는 도메인 모델이다. 기존 도메인은 `backend/core/`에 있고, 둘을 섞지 않는다.

## Required Reads

1. [../docs/architecture/hexagonal.md](../docs/architecture/hexagonal.md): 구조와 코드 관례
2. [../docs/architecture/도메인모델.md](../docs/architecture/도메인모델.md): 도메인 규칙 원문

`core/docs/domain-modeling-rules.md`와 `docs/architecture/foundations.md`의 "도메인은 JPA를 모른다", feature 패키지 규칙은 이 모듈에 적용하지 않는다.

## Rules

- 코드를 쓰기 전에 `write-backend-code` 스킬(`../../.claude/skills/write-backend-code/SKILL.md`)을 읽는다.
- 다른 backend 모듈에 의존하지 않고, 아직 다른 모듈이 이 모듈에 의존하게 하지도 않는다.
- 규칙이 문서와 다르거나 문서에 없으면 같은 변경에서 `도메인모델.md`를 고친다.
- `RULES.md` 2-1의 10초 신선도 규칙은 기존 코드의 것이다. 이 모듈에는 넣지 않고 `도메인모델.md`의 체결 규칙과 [../docs/architecture/market-data.md](../docs/architecture/market-data.md)를 따른다.
- 새 엔티티의 매핑은 `src/main/resources/META-INF/orm.xml`에 모든 필드를 적는다. 빠뜨리면 오류 없이 JPA 기본값(즉시 로딩, enum 숫자 저장, 소수 2자리)이 쓰인다.
- 새 엔티티는 `EntityMappingTest`의 관리 클래스에 추가하고 저장과 조회를 확인한다.

## Verification

```bash
cd backend
./gradlew :domain:check --console=plain
```
