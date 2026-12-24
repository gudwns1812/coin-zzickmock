package coin.coinzzickmock.domain.member;

import static coin.coinzzickmock.domain.member.MemberFixture.PASSWORD;
import static coin.coinzzickmock.domain.member.MemberFixture.encoder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.shared.Email;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class MemberTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void 아이디와_비밀번호로_가입하면_활동_중인_일반_회원이_된다() {
        Member member = MemberFixture.passwordMember();

        assertThat(member.getName()).isEqualTo("홍길동");
        assertThat(member.getNickname()).isEqualTo("코인왕");
        assertThat(member.getEmail()).isEqualTo(new Email("user@example.com"));
        assertThat(member.getPhoneNumber()).isEqualTo("010-1234-5678");
        assertThat(member.getRole()).isEqualTo(MemberRole.USER);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isActive()).isTrue();
        assertThat(member.isAdmin()).isFalse();
        assertThat(member.getWithdrawnAt()).isNull();
        assertThat(member.getGoogleIdentity()).isNull();
        assertThat(member.getPasswordCredential().getLoginId()).isEqualTo("trader");
    }

    @Test
    void 구글_계정으로_가입하면_비밀번호가_없다() {
        Member member = MemberFixture.googleMember();

        assertThat(member.isActive()).isTrue();
        assertThat(member.getPasswordCredential()).isNull();
        assertThat(member.getGoogleIdentity().getSubject()).isEqualTo("google-1");
        assertThat(member.getGoogleIdentity().getEmail()).isEqualTo(new Email("google@example.com"));
    }

    @Test
    void 구글_계정_없이_구글로_가입할_수_없다() {
        assertThatNullPointerException()
                .isThrownBy(() -> Member.registerWithGoogle(MemberFixture.info("코인왕"), null));
        assertThatIllegalArgumentException().isThrownBy(() -> MemberFixture.google(" "));
    }

    @Test
    void 비밀번호는_해시로_바꿔_저장한다() {
        assertThat(MemberFixture.passwordMember().getPasswordCredential().getPasswordHash())
                .isEqualTo("hash:" + PASSWORD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345678", "12345678901234567890"})
    void 비밀번호는_8자부터_20자까지_쓸_수_있다(String password) {
        Member member = Member.registerWithPassword(MemberFixture.info("코인왕"), "trader", password, encoder());

        assertThat(member.verifyPassword(password, encoder())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234567", "123456789012345678901", "         "})
    void 길이가_맞지_않거나_빈_비밀번호는_거절한다(String password) {
        assertThatIllegalArgumentException().isThrownBy(
                () -> Member.registerWithPassword(MemberFixture.info("코인왕"), "trader", password, encoder()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "tra der", "trader ", "tra\tder", "tra\u3000der", "tra\u00a0der", "tra\u200bder"})
    void 비었거나_공백이나_보이지_않는_문자가_있는_아이디는_거절한다(String loginId) {
        assertThatIllegalArgumentException().isThrownBy(() -> MemberFixture.passwordMember(loginId));
    }

    @Test
    void 아이디는_64자까지_쓸_수_있다() {
        String longest = "a".repeat(64);

        assertThat(MemberFixture.passwordMember(longest).getPasswordCredential().getLoginId()).isEqualTo(longest);
        assertThatIllegalArgumentException().isThrownBy(() -> MemberFixture.passwordMember(longest + "a"));
    }

    @Test
    void 비밀번호의_앞뒤_공백도_비밀번호의_일부이다() {
        Member member = Member.registerWithPassword(MemberFixture.info("코인왕"), "trader", " password1 ", encoder());

        assertThat(member.verifyPassword(" password1 ", encoder())).isTrue();
        assertThat(member.verifyPassword("password1", encoder())).isFalse();
    }

    @Test
    void 탈퇴해도_회원_정보와_로그인_방법을_지우지_않는다() {
        Member member = MemberFixture.passwordMember();
        member.linkGoogle(MemberFixture.google("google-1"));

        member.withdraw(NOW);

        assertThat(member).usingRecursiveComparison()
                .ignoringFields("status", "withdrawnAt", "googleIdentity", "passwordCredential")
                .isEqualTo(MemberFixture.passwordMember());
        assertThat(member.getGoogleIdentity()).isNotNull();
        assertThat(member.getPasswordCredential()).isNotNull();
    }

    @Test
    void 구글_회원이_비밀번호_로그인을_연결한다() {
        Member member = MemberFixture.googleMember();

        member.linkPassword("trader", PASSWORD, encoder());

        assertThat(member.getPasswordCredential().getLoginId()).isEqualTo("trader");
        assertThat(member.verifyPassword(PASSWORD, encoder())).isTrue();
        assertThatIllegalStateException().isThrownBy(() -> member.linkPassword("other", PASSWORD, encoder()));
    }

    @Test
    void 비밀번호_회원이_구글_로그인을_연결한다() {
        Member member = MemberFixture.passwordMember();

        member.linkGoogle(MemberFixture.google("google-1"));

        assertThat(member.getGoogleIdentity().getSubject()).isEqualTo("google-1");
        assertThatIllegalStateException().isThrownBy(() -> member.linkGoogle(MemberFixture.google("google-2")));
    }

    @Test
    void 비밀번호가_다르거나_비밀번호_로그인이_없으면_맞지_않는다() {
        assertThat(MemberFixture.passwordMember().verifyPassword("password2", encoder())).isFalse();
        assertThat(MemberFixture.googleMember().verifyPassword(PASSWORD, encoder())).isFalse();
    }

    @Test
    void 탈퇴하면_일시를_남기고_로그인할_수_없다() {
        Member member = MemberFixture.passwordMember();

        member.withdraw(NOW);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.getWithdrawnAt()).isEqualTo(NOW);
        assertThat(member.isActive()).isFalse();
        assertThat(member.verifyPassword(PASSWORD, encoder())).isFalse();
    }

    @Test
    void 탈퇴한_회원은_다시_탈퇴하거나_로그인_방법을_연결할_수_없다() {
        Member withPassword = MemberFixture.passwordMember();
        Member withGoogle = MemberFixture.googleMember();
        withPassword.withdraw(NOW);
        withGoogle.withdraw(NOW);

        assertThatIllegalStateException().isThrownBy(() -> withPassword.withdraw(NOW));
        assertThatIllegalStateException().isThrownBy(() -> withPassword.linkGoogle(MemberFixture.google("google-2")));
        assertThatIllegalStateException().isThrownBy(() -> withGoogle.linkPassword("trader", PASSWORD, encoder()));
    }

    @Test
    void 관리자_권한이_있으면_관리자이다() {
        Member member = MemberFixture.passwordMember();
        ReflectionTestUtils.setField(member, "role", MemberRole.ADMIN);

        assertThat(member.isAdmin()).isTrue();
    }
}
