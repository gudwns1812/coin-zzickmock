---
name: write-backend-tests
description: 백엔드 테스트 코드의 이름과 구성 규칙. backend/*/src/test에 테스트를 새로 쓰거나 고치기 전에 반드시 읽는다. 기능 구현에 딸린 테스트를 쓸 때, 서브에이전트가 테스트를 쓸 때도 적용한다.
---

# 백엔드 테스트 작성

## 이름은 한글로 쓴다

테스트 메서드 이름은 **지켜야 할 규칙을 한글 문장으로** 쓰고, 띄어쓰기는 `_`로 바꾼다. 테스트 결과 목록만 읽어도 명세처럼 이해되어야 한다.

```java
// 나쁨
void rejectsLeverageOutsideLimit()
void 레버리지_테스트()

// 좋음
void 최대_레버리지를_넘으면_거절한다()
```

- `@Test`, `@ParameterizedTest`, `@Property` 모두 같다. jqwik의 `@Property`에는 `@DisplayName`이 적용되지 않으므로 `@DisplayName` 대신 메서드 이름으로 통일한다.
- 용어는 `backend/docs/architecture/도메인모델.md`의 말을 쓴다. `setter`, `DB`처럼 굳은 말은 영어로 둔다.
- 메서드 이름은 숫자로 시작할 수 없다. `10초가_지나면` 대신 `받은_지_10초가_지나면`으로 쓴다.
- 클래스 이름은 `MarketTest`, `MarketPropertyTest`처럼 영어로 둔다. 변이 테스트 러너가 이 이름으로 대상을 찾는다.
- 픽스처, `@BeforeEach`, `@Provide` 같은 보조 메서드는 영어로 둔다.
- 영어 이름인 기존 테스트는 일괄로 바꾸지 않는다. 고치는 테스트 메서드만 한글로 바꾼다.

## 구성

- 테스트 데이터는 `MemberFixture` 같은 픽스처 클래스의 정적 메서드로 만든다.
- 포트 단위 테스트는 `provided`/`required` 패키지를 그대로 따라 둔다.
- 웹 계층은 `@WebMvcTest`, 통합 테스트는 `@SpringBootTest`를 쓴다.

## 끝내기 전에

1. 추가하거나 고친 테스트에 영어 이름이 남았는지 본다. `backend/domain`은 `TestNamingTest`가 막지만 다른 모듈은 직접 확인한다.
2. `harden-backend-tests` 스킬로 결함 검출력을 확인한다.
