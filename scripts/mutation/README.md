# 백엔드 변이 테스트

제품 코드를 조금씩 망가뜨린 변이를 만들고 테스트가 알아채는지 본다. 살아남은 변이는 테스트가 놓치는 결함의 예다. 변이는 PIT가 만들고, 넓은 입력은 jqwik 속성 기반 테스트가 만든다.

```bash
npm run mutation                                   # main 대비 추가/수정된 테스트
npm run mutation -- LiquidationPolicyTest          # 테스트 지정
npm run mutation -- FooTest --class Bar            # 대상 클래스 지정
npm run mutation:selftest                          # 러너 자체 테스트
```

| 옵션 | 기본값 | 의미 |
|---|---|---|
| `--dry-run` | | 대상만 출력한다 |
| `--class` | 이름으로 추론 | 변이할 제품 클래스. 여러 번 쓸 수 있다 |
| `--base` | `main` | 변경 비교 기준 |
| `--baseline` | | 이전 `summary.json`과 비교한다. 두 실행에 모두 있는 클래스만 센다 |
| `--seed` | `20260101` | 속성 기반 테스트의 seed |
| `--examples` | `200` | 속성마다 만드는 입력 수 |

종료 코드: 0 완료(살아남은 변이가 있어도 0), 1 Gradle/PIT 실패, 2 대상 없음이나 잘못된 인자.

## 대상 찾기

테스트 이름에서 `Test`를 떼고 뒤 단어를 줄여 가며, 같은 패키지이거나 import한 클래스를 찾는다. `LiquidationPolicyPropertyTest`는 `LiquidationPolicy`가 된다. 못 찾으면 추측하지 않고 `SKIP`으로 알린다.

- 같은 모듈에서 같은 클래스를 맡는 다른 단위 테스트도 함께 실행한다.
- `app`의 테스트가 `core`의 클래스를 검증하는 경우도 변이한다.
- `integration` 태그 테스트는 변이마다 스프링이나 MySQL을 띄우게 되므로 제외한다.

## 증거: `.mutation-evidence/<시각>-<pid>/`

- `summary.json`: 클래스별 점수, 잡지 못한 변이(`undetected`), 비교 결과. 가장 먼저 읽는다. `files`는 실행 당시 대상과 테스트의 `git hash-object` 값이라 증거가 현재 코드와 맞는지 확인할 때 쓴다.
- `<module>/index.html`: PIT 리포트
- `gradle.log`: 실행 로그

`score`는 전체 변이 중, `strength`는 테스트가 실행한 변이 중 잡은 비율이다. 동치 변이 때문에 100%가 목표는 아니다.

`TIMED_OUT`은 변이가 무한 루프를 만든 것으로 보고 잡은 것으로 세며, 개수와 위치를 따로 출력한다. 반복문과 관련 없는 변이라면 테스트가 느린 것일 수 있다. `--examples`를 낮춰 다시 실행하고, 그래도 남으면 `backend.mutation-test.gradle.kts`에 PIT의 `--timeoutConst`(기본 4000ms)를 늘려 넣는다.

여러 줄에 걸친 문장의 변이는 문장의 첫 줄로 표시된다.

동시에 하나만 실행할 수 있다. 겹치면 뒤에 시작한 쪽이 종료 코드 2로 끝난다.

## 속성 기반 테스트의 seed

`./gradlew test`와 PIT는 기본 seed가 고정이라 CI 결과가 흔들리지 않는다. 다른 입력을 탐색하려면 `./gradlew :app:test -Pproperty.seed=123 -Pproperty.examples=10000`을 쓴다.

## 도구 선택

- jqwik은 1.9.3으로 고정한다. 1.10부터 AI 코딩 에이전트와 함께 쓰지 말라는 조항이 있어 올리지 않는다. JUnit Platform 1.x용으로 빌드됐지만 JUnit 6에서 동작한다. JUnit을 올리다 깨지면 다른 도구로 옮긴다.
- jqwik에는 전역 seed 설정이 없어 `backend/gradle/property-test`의 훅이 모든 모듈의 속성에 seed를 넣는다.
- PIT 실행에서는 jqwik의 실패 입력 저장과 축소를 끈다. 한 변이의 실패가 다른 변이의 입력을 바꾸지 않게 하기 위해서다.
- CI에는 넣지 않았다. `check`는 `mutationTest`를 실행하지 않는다.
