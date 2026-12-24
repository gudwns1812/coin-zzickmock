package coin.coinzzickmock.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.shared.Email;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class MemberRegisterInfoTest {
    static Stream<String> validNicknames() {
        return Stream.of("코인", "a_b-1 2", "가".repeat(30), "𠀀".repeat(30));
    }

    @ParameterizedTest
    @MethodSource("validNicknames")
    void 닉네임은_2자부터_30자까지_쓸_수_있다(String nickname) {
        assertThat(MemberFixture.info(nickname).nickname()).isEqualTo(nickname);
    }

    static Stream<String> invalidNicknames() {
        return Stream.of("", "가", " 가 ", "가".repeat(31), "코인!", "코인<b>", "__", "- -");
    }

    @ParameterizedTest
    @MethodSource("invalidNicknames")
    void 길이나_문자가_맞지_않는_닉네임은_거절한다(String nickname) {
        assertThatIllegalArgumentException().isThrownBy(() -> MemberFixture.info(nickname));
    }

    @Test
    void 닉네임의_앞뒤_공백을_없애고_이어진_공백은_하나로_줄인다() {
        assertThat(MemberFixture.info("  코인 \t 왕 ").nickname()).isEqualTo("코인 왕");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void 이름과_전화번호는_비워_둘_수_없다(String blank) {
        Email email = new Email("user@example.com");

        assertThatIllegalArgumentException().isThrownBy(() -> new MemberRegisterInfo(blank, "코인왕", email, "010"));
        assertThatIllegalArgumentException().isThrownBy(() -> new MemberRegisterInfo("홍길동", "코인왕", email, blank));
    }

    @Test
    void 이름은_100자_전화번호는_30자까지_쓸_수_있다() {
        Email email = new Email("user@example.com");
        String name = "가".repeat(100);
        String phoneNumber = "0".repeat(30);

        assertThat(new MemberRegisterInfo(name, "코인왕", email, phoneNumber).name()).isEqualTo(name);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MemberRegisterInfo(name + "가", "코인왕", email, phoneNumber));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MemberRegisterInfo(name, "코인왕", email, phoneNumber + "0"));
    }

    @Test
    void 이메일은_필수이다() {
        assertThatNullPointerException().isThrownBy(() -> new MemberRegisterInfo("홍길동", "코인왕", null, "010"));
    }
}
