package coin.coinzzickmock.domain;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaFieldAccess.AccessType;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import coin.coinzzickmock.domain.position.LiquidationPolicy;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import org.hibernate.annotations.NaturalId;
import org.hibernate.proxy.HibernateProxy;
import org.hibernate.proxy.LazyInitializer;
import org.junit.jupiter.api.Test;

/** docs/architecture/hexagonal.md의 도메인 규칙을 강제한다. */
class HexagonalArchitectureTest {
    private static final String DOMAIN = "coin.coinzzickmock.domain";
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(DOMAIN);

    @Test
    void 도메인은_자기_자신과_매핑_라이브러리에만_의존한다() {
        classes().should().onlyDependOnClassesThat().resideInAnyPackage(
                DOMAIN + "..", "java..", "jakarta.persistence..", "org.hibernate..", "org.jspecify..",
                "org.springframework.util..", "lombok..").check(CLASSES);
    }

    /** 엔티티와 관계의 종류만 도메인에 남긴다. 테이블, 컬럼, 로딩 방식, 연쇄 저장은 META-INF/orm.xml에 둔다. */
    @Test
    void DB_저장_방식은_도메인_코드에_적지_않는다() {
        noClasses().should().dependOnClassesThat(resideInAnyPackage("jakarta.persistence..", "org.hibernate..")
                .and(not(belongToAnyOf(Entity.class, MappedSuperclass.class, Embeddable.class, Id.class,
                        OneToOne.class, OneToMany.class, ManyToOne.class, NaturalId.class,
                        // 관계 어노테이션의 기본값에 들어 있다. 직접 지정하는 것은 아래에서 막는다.
                        FetchType.class, CascadeType.class,
                        HibernateProxy.class, LazyInitializer.class)))).check(CLASSES);
        noFields().that().areAnnotatedWith(OneToOne.class).or().areAnnotatedWith(OneToMany.class)
                .or().areAnnotatedWith(ManyToOne.class)
                .should(haveRelationDetails()).allowEmptyShould(true).check(CLASSES);
    }

    @Test
    void 애그리거트_사이에_순환_의존이_없다() {
        slices().matching(DOMAIN + ".(*)..").should().beFreeOfCycles().check(CLASSES);
    }

    @Test
    void 공유_패키지는_애그리거트에_의존하지_않는다() {
        noClasses().that().resideInAPackage(DOMAIN + ".shared..").should().dependOnClassesThat()
                .resideInAnyPackage(aggregatePackages()).check(CLASSES);
    }

    @Test
    void 다른_애그리거트를_변경하는_메서드를_부르지_않는다() {
        classes().should(notCallMethodsThatChangeOtherAggregates()).check(CLASSES);
    }

    /** 필요한 값만 받는다. 상태를 넘기지 않는 정적 계산은 빌려 쓸 수 있다. */
    @Test
    void 엔티티가_아닌_객체는_다른_애그리거트의_엔티티를_받지_않는다() {
        classes().that().areNotAnnotatedWith(Entity.class)
                // 평가 가격을 찾는 열쇠로만 Market을 쓴다.
                .and().doNotBelongToAnyOf(LiquidationPolicy.class)
                .should(notUseEntitiesOfOtherAggregates()).check(CLASSES);
    }

    @Test
    void 도메인에_setter를_두지_않는다() {
        noMethods().should().haveNameMatching("set[A-Z].*").check(CLASSES);
    }

    private static ArchCondition<JavaField> haveRelationDetails() {
        return new ArchCondition<>("have relation details such as fetch or cascade") {
            @Override
            public void check(JavaField field, ConditionEvents events) {
                field.getAnnotations().stream()
                        .filter(annotation -> annotation.getRawType().getPackageName().equals("jakarta.persistence"))
                        .filter(annotation -> annotation.getProperties().keySet().stream()
                                .anyMatch(annotation::hasExplicitlyDeclaredProperty))
                        .forEach(annotation -> events.add(SimpleConditionEvent.satisfied(field, annotation.getDescription())));
            }
        };
    }

    private static String[] aggregatePackages() {
        return CLASSES.stream().map(HexagonalArchitectureTest::sliceOf).distinct()
                .filter(slice -> !slice.equals("shared")).map(slice -> DOMAIN + "." + slice + "..").toArray(String[]::new);
    }

    private static String sliceOf(JavaClass type) {
        return type.getPackageName().substring(DOMAIN.length() + 1).split("\\.")[0];
    }

    /** 자기 필드에 값을 대입하거나, 그런 메서드를 같은 클래스 안에서 부르는 메서드를 변경 메서드로 본다. 컬렉션 변경은 잡지 못한다. */
    private static ArchCondition<JavaClass> notCallMethodsThatChangeOtherAggregates() {
        return new ArchCondition<>("not call methods that change other aggregates") {
            @Override
            public void check(JavaClass caller, ConditionEvents events) {
                caller.getCodeUnitAccessesFromSelf().stream()
                        .filter(access -> access.getTargetOwner().getPackageName().startsWith(DOMAIN + "."))
                        .filter(access -> !sliceOf(access.getTargetOwner()).equals(sliceOf(caller)))
                        .filter(HexagonalArchitectureTest::changesTarget)
                        .forEach(access -> events.add(SimpleConditionEvent.violated(caller, access.getDescription())));
            }
        };
    }

    private static ArchCondition<JavaClass> notUseEntitiesOfOtherAggregates() {
        return new ArchCondition<>("not use entities of other aggregates") {
            @Override
            public void check(JavaClass user, ConditionEvents events) {
                Stream<JavaType> declared = Stream.concat(
                        user.getFields().stream().map(JavaField::getType),
                        user.getCodeUnits().stream().flatMap(unit ->
                                Stream.concat(unit.getParameterTypes().stream(), Stream.of(unit.getReturnType()))));
                Stream<JavaClass> called = user.getCodeUnitAccessesFromSelf().stream()
                        .filter(access -> access.getTarget().resolveMember()
                                .filter(member -> !member.getModifiers().contains(JavaModifier.STATIC)).isPresent())
                        .map(JavaAccess::getTargetOwner);

                Stream.concat(declared.flatMap(type -> type.getAllInvolvedRawTypes().stream()), called)
                        .filter(type -> type.isAnnotatedWith(Entity.class) && !sliceOf(type).equals(sliceOf(user)))
                        .distinct()
                        .forEach(type -> events.add(SimpleConditionEvent.violated(
                                user, user.getName() + " uses " + type.getName())));
            }
        };
    }

    private static boolean changesTarget(JavaAccess<?> access) {
        return access.getTarget().resolveMember()
                .filter(member -> member instanceof JavaMethod && !member.getModifiers().contains(JavaModifier.STATIC))
                .filter(member -> assignsField((JavaMethod) member, new HashSet<>()))
                .isPresent();
    }

    private static boolean assignsField(JavaMethod method, Set<JavaMethod> visited) {
        if (!visited.add(method)) {
            return false;
        }
        return method.getFieldAccesses().stream().anyMatch(field -> field.getAccessType() == AccessType.SET)
                || method.getMethodCallsFromSelf().stream()
                .filter(call -> call.getTargetOwner().equals(method.getOwner()))
                .flatMap(call -> call.getTarget().resolveMember().stream())
                .anyMatch(called -> assignsField(called, visited));
    }
}
