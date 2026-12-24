package coin.coinzzickmock.domain.member;

import coin.coinzzickmock.domain.shared.Email;

public final class MemberFixture {
    public static final String PASSWORD = "password1";

    private MemberFixture() {
    }

    public static Member passwordMember() {
        return passwordMember("trader");
    }

    public static Member passwordMember(String loginId) {
        return Member.registerWithPassword(info("코인왕"), loginId, PASSWORD, encoder());
    }

    public static Member googleMember() {
        return Member.registerWithGoogle(info("코인왕"), google("google-1"));
    }

    public static GoogleIdentity google(String subject) {
        return GoogleIdentity.of(subject, new Email("google@example.com"));
    }

    public static MemberRegisterInfo info(String nickname) {
        return new MemberRegisterInfo("홍길동", nickname, new Email("user@example.com"), "010-1234-5678");
    }

    public static PasswordEncoder encoder() {
        return new PasswordEncoder() {
            @Override
            public String encode(String password) {
                return "hash:" + password;
            }

            @Override
            public boolean matches(String password, String passwordHash) {
                return encode(password).equals(passwordHash);
            }
        };
    }
}
