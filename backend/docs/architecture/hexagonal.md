# 헥사고날 아키텍처 가이드

## 기술 스택

- Java 25, Spring Boot 4.0.x
- Spring Data JPA, Spring Web, Bean Validation, Spring Security
- DB: H2(테스트), MySQL(운영)
- Lombok, JUnit 5, Mockito, ArchUnit, SpotBugs

## 아키텍처

- 헥사고날 아키텍처 + 도메인 모델 패턴
- 의존성 방향: 외부(Actor) → 어댑터 → 애플리케이션 → 도메인 (안쪽으로만)
- ArchUnit `HexagonalArchitectureTest`로 계층 의존성을 강제한다. 위반하면 빌드가 실패한다.

## 계층

- **Domain Layer**: 핵심 비즈니스 규칙. 다른 계층에 의존하지 않는다. 도메인 객체가 곧 JPA 엔티티이지만, 도메인 코드에는 엔티티와 관계의 종류만 표시하고 DB에 저장하는 방법은 `orm.xml`에 둔다.
- **Application Layer**: 포트(인터페이스)를 정의하고 구현한다.
- **Adapter Layer**: 외부 연동(웹, DB, 메일, 보안). 포트를 구현하거나 호출한다.

## 패키지

```text
coin.coinzzickmock
├── domain
│   ├── member            // 회원 애그리거트
│   └── shared            // 공유 값 객체
├── application
│   └── member
│       ├── provided      // 드라이빙 포트 (어댑터가 호출하는 서비스 인터페이스)
│       └── required      // 드리븐 포트 (서비스가 필요로 하는 인터페이스)
└── adapter
    ├── webapi            // REST 컨트롤러 (+ dto)
    ├── persistence       // JPA 구현
    ├── integration       // 외부 시스템 연동 (Bitget, 메일 등)
    └── security          // 인증/암호화
```

### 전환 중인 모듈

기존 코드(`core`, `app`, `storage` 등)는 그대로 두고 새 도메인을 Gradle 모듈 `backend/domain`에 따로 만든다.

- 다른 모듈은 아직 `domain`에 의존하지 않는다. `app`이 `coin.coinzzickmock` 아래를 스캔하므로, 테이블이 준비되기 전에 연결하면 새 엔티티가 운영 앱에 올라온다. `architectureLint`가 막는다.
- `domain`에는 `architectureLint` 대신 이 모듈의 `HexagonalArchitectureTest`를 적용한다.
- 기능을 새 구조로 옮길 때마다 해당하는 기존 코드를 지운다.

각 도메인과 애플리케이션은 `domain/<name>`, `application/<name>/{provided,required}` 구조를 똑같이 반복한다.

## 애그리거트와 애플리케이션 컴포넌트 의존관계

### 용어

- `domain` 아래 첫 번째 패키지는 각각 하나의 애그리거트다. 단, 공유 값 객체를 두는 `shared`는 예외다.
- `application` 아래 첫 번째 패키지는 같은 이름의 애그리거트에 대한 애플리케이션 서비스 패키지다.
- 위에서 구분한 패키지를 **슬라이스(slice)** 라고 부른다.
- 같은 이름의 도메인 슬라이스와 애플리케이션 서비스 슬라이스를 묶어 **애플리케이션 컴포넌트**라고 한다.

### 규칙

- 애그리거트는 다른 애그리거트 루트를 직접 참조할 수 있다. `Order → Member`처럼 `@ManyToOne`으로 한 방향으로만 연결하고, `orm.xml`에서 `LAZY`로 지정한다.
- 다른 애그리거트의 엔티티는 엔티티만 참조한다. 값 객체와 도메인 서비스는 엔티티를 통째로 받지 않고 필요한 값만 받는다. `CoinPrice` 같은 값 객체는 어디서나 쓸 수 있다. `LiquidationPolicy`는 평가 가격을 찾는 열쇠로 `Market`을 쓰므로 예외다.
- 다른 애그리거트에서는 조회 메서드(getter 등)와 레코드 메서드만 사용한다. 변경하는 메서드는 호출할 수 없다.
- 다른 애그리거트를 변경해야 하면 애플리케이션 서비스가 그 컴포넌트의 `provided` 포트를 호출한다.
- 애플리케이션 서비스는 다른 애플리케이션 서비스의 `provided` 포트 인터페이스와 DTO를 사용할 수 있다. 구현 클래스에는 직접 접근하지 않는다.
- 도메인과 애플리케이션 서비스의 슬라이스는 순환 의존성을 허용하지 않는다. 단방향 의존만 가능하다.

### 검증

상태를 변경하는 애플리케이션 서비스에는 `@Service`와 `@Transactional`을 묶은 커스텀 어노테이션 `@WriteService`를 붙인다.

ArchUnit으로 다음을 검사한다.

- 엔티티를 변경하는 메서드는 같은 애그리거트 안이나 같은 컴포넌트의 `@WriteService`에서만 호출한다. 자기 필드에 값을 대입하는 메서드와, 그런 메서드를 같은 클래스 안에서 부르는 메서드를 변경 메서드로 본다. `list.add()` 같은 컬렉션 변경은 이 방식으로 잡지 못한다.
- 다른 컴포넌트의 애플리케이션 서비스는 `provided` 패키지로만 접근한다.
- 엔티티가 아닌 객체는 다른 애그리거트의 엔티티를 받지 않는다. 정적 계산 메서드는 부를 수 있다.
- 슬라이스 사이에 순환 의존이 없다.

## 포트 패턴

- **provided**: 드라이빙 포트 인터페이스. 예) `MemberRegister`, `MemberFinder`, `MemberAuthenticator`
  - 구현체는 `application.member`의 `~Service` 클래스다. 예) `MemberModifyService`, `MemberQueryService`
  - 컨트롤러는 구현체가 아닌 포트 인터페이스에 의존한다.
- **required**: 서비스가 의존하는 드리븐 포트 인터페이스. 예) `MemberRepository`, `EmailSender`
  - 구현은 adapter 계층(JPA, 메일 발송기)이 담당한다.
- 도메인이 필요로 하는 기술 추상화(예: `PasswordEncoder`)는 도메인에 인터페이스를 두고 `adapter/security`에서 구현한다.

## 도메인 모델 관례

- 도메인 코드에 쓸 수 있는 매핑 어노테이션은 `@Entity`, `@MappedSuperclass`, `@Embeddable`, `@Id`, `@NaturalId`, `@OneToOne`, `@OneToMany`, `@ManyToOne`뿐이다. 관계 어노테이션에는 속성을 적지 않는다.
- 테이블과 컬럼 이름, 길이, 자릿수, null 허용, enum 저장 방식, id 생성, 로딩 방식, 연쇄 저장은 `backend/domain/src/main/resources/META-INF/orm.xml`에 둔다. `HexagonalArchitectureTest`가 도메인 코드에 섞이지 않는지 검사한다.
- 엔티티는 `AbstractEntity`를 상속한다. `id`와 `equals`/`hashCode`(HibernateProxy 안전)를 공통으로 제공한다.
- 생성은 필요에 따라 정적 팩터리 메서드를 사용한다. 예) `Member.register(...)`
- JPA용 기본 생성자는 `@NoArgsConstructor(access = PROTECTED)`로 만든다.
- 상태 변경은 의미 있는 도메인 메서드로만 한다. 예) `activate()`, `deactivate()`, `updateInfo()`. setter는 금지한다.
- 불변식은 메서드 진입 시 `Assert.state(...)`, `Assert.isTrue(...)`로 검증한다.
- 값 객체는 `record`로 만들고 컴팩트 생성자에서 검증한다. 예) `Email`
- null 방지: `Objects.requireNonNull(...)`을 쓰고, 패키지에 `@NullMarked`(`package-info.java`)를 적용한다.
- 애그리거트 내부 엔티티의 메서드는 package-private으로 캡슐화한다. 예) `MemberDetail`

## 애플리케이션 서비스 관례

- 조회 전용 서비스와 변경 서비스를 분리한다. 예) `MemberQueryService`, `MemberModifyService`
- 표준 애노테이션 묶음
  - 변경: `@WriteService @Validated @RequiredArgsConstructor`
  - 조회: `@Service @Transactional(readOnly = true) @Validated @RequiredArgsConstructor`
- 의존성은 `private final` 필드와 생성자 주입(`@RequiredArgsConstructor`)으로 받는다.
- 입력 검증은 포트 메서드 파라미터에 `@Valid`를 붙이고, DTO에 Bean Validation 제약을 둔다.
- 도메인 규칙은 도메인에, 조율과 중복 검사와 트랜잭션 경계는 서비스에 둔다.

## 어댑터 관례

- 웹은 `@RestController` + `@RequiredArgsConstructor`를 쓰고 포트 인터페이스를 주입받는다.
- 요청/응답 DTO는 `record`로 만든다. 응답 DTO는 `of(...)` 정적 팩터리로 변환한다.
- 예외 처리는 `@ControllerAdvice`(`ApiControllerAdvice`)에서 `ProblemDetail`로 통일한다.
- `MemberRepository`는 Spring Data `Repository`를 상속하고 필요한 메서드만 선언한다.

### 트랜잭션과 잠금

- 격리 수준은 `READ COMMITTED`를 쓴다. 기존 코드는 새 구조로 옮길 때까지 MySQL 기본값인 `REPEATABLE READ`로 둔다.
- 돈이나 상태를 바꿀 때는 먼저 잠그고 읽은 값으로 계산한다. 잠그지 않고 읽은 값은 그사이 바뀔 수 있다.
- 서버가 여러 대 떠 있어도 결과가 같아야 한다. 무중단 배포 중에는 두 서버가 같은 일을 함께 한다.
  - 스케줄러: `FOR UPDATE SKIP LOCKED`로 여러 건을 묶어 가져온다. "아직 처리 안 됨" 조건을 함께 걸고, 처리와 완료 표시를 한 트랜잭션에서 한다.
  - 주문 체결, 취소, 수정: `FOR UPDATE`로 기다린 뒤 아직 대기 중인지 다시 확인한다. 건너뛰면 체결을 놓치므로 `SKIP LOCKED`를 쓰지 않는다.
- 여러 테이블을 잠글 때는 모든 흐름에서 같은 순서로 잠근다.
- 잠그는 조회에는 인덱스를 쓴다. `READ COMMITTED`에서도 인덱스가 없으면 관계없는 행까지 훑으며 기다린다.

## 데이터 전달 객체

- 요청 DTO(`MemberRegisterRequest`)는 `toInfo()`로 도메인 입력 객체(`MemberRegisterInfo`)로 변환한 뒤 도메인에 전달한다.
- 도메인은 웹 DTO를 직접 받지 않는다.

## 테스트 관례

- 테스트 메서드 이름은 한글 문장으로 쓴다. 규칙은 `.claude/skills/write-backend-tests/SKILL.md`에 있고 `TestNamingTest`가 검사한다.
- 테스트 데이터는 `MemberFixture` 같은 픽스처 클래스의 정적 메서드로 생성한다.
- 포트 단위 테스트는 `provided`/`required` 패키지를 미러링해 작성한다.
- 웹 계층은 `@WebMvcTest`, 통합 테스트는 `@SpringBootTest`를 쓴다.
- 아키텍처 규칙 위반은 `HexagonalArchitectureTest`로 자동 검증한다.
- 빌드 시 SpotBugs 정적 분석을 통과해야 한다.

## 네이밍

- 인바운드 포트: 동작 주체 명사. 예) `MemberRegister`, `MemberFinder`
- 서비스 구현: `<도메인><책임>Service`
- 아웃바운드 포트: `<도메인>Repository`, `<기능>Sender`
- 예외: `<상황>Exception`. 예) `DuplicateEmailException`, `LoginFailedException`
