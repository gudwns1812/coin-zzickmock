package coin.coinzzickmock.domain;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;

/** .claude/skills/write-backend-tests/SKILL.md의 이름 규칙을 강제한다. */
class TestNamingTest {
    @Test
    void 테스트_이름은_한글로_쓴다() {
        methods().that().areAnnotatedWith(Test.class).or().areAnnotatedWith(ParameterizedTest.class)
                .or().areAnnotatedWith(Property.class)
                .should().haveNameMatching(".*[가-힣].*")
                .check(new ClassFileImporter().withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS)
                        .importPackagesOf(TestNamingTest.class));
    }
}
