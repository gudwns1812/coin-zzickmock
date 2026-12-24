package coin.coinzzickmock.domain.member;

import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Email;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToOne;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 로그인 방법은 아이디/비밀번호와 구글이고, 회원은 둘 중 하나 이상을 가진다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends AbstractEntity {
    private String name;
    private String nickname;
    private Email email;
    private String phoneNumber;

    private MemberRole role;
    private MemberStatus status;
    private @Nullable Instant withdrawnAt;

    @OneToOne
    private @Nullable GoogleIdentity googleIdentity;

    @OneToOne
    private @Nullable PasswordCredential passwordCredential;

    public static Member registerWithPassword(
            MemberRegisterInfo info, String loginId, String password, PasswordEncoder encoder) {
        Member member = register(info);
        member.passwordCredential = PasswordCredential.create(loginId, password, encoder);

        return member;
    }

    public static Member registerWithGoogle(MemberRegisterInfo info, GoogleIdentity googleIdentity) {
        Member member = register(info);
        member.googleIdentity = Objects.requireNonNull(googleIdentity);

        return member;
    }

    private static Member register(MemberRegisterInfo info) {
        Member member = new Member();
        member.name = info.name();
        member.nickname = info.nickname();
        member.email = info.email();
        member.phoneNumber = info.phoneNumber();
        member.role = MemberRole.USER;
        member.status = MemberStatus.ACTIVE;

        return member;
    }

    public void linkGoogle(GoogleIdentity googleIdentity) {
        requireActive();
        Assert.state(this.googleIdentity == null, "이미 구글 계정이 연결되어 있습니다");

        this.googleIdentity = Objects.requireNonNull(googleIdentity);
    }

    public void linkPassword(String loginId, String password, PasswordEncoder encoder) {
        requireActive();
        Assert.state(passwordCredential == null, "이미 아이디와 비밀번호가 있습니다");

        this.passwordCredential = PasswordCredential.create(loginId, password, encoder);
    }

    /** 탈퇴했거나 비밀번호 로그인이 없는 회원은 언제나 맞지 않는다. */
    public boolean verifyPassword(String password, PasswordEncoder encoder) {
        return isActive() && passwordCredential != null && passwordCredential.matches(password, encoder);
    }

    /** 남은 포지션과 주문이 있는지는 회원 서비스가 먼저 확인한다. */
    public void withdraw(Instant now) {
        requireActive();

        this.status = MemberStatus.WITHDRAWN;
        this.withdrawnAt = Objects.requireNonNull(now);
    }

    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }

    public boolean isAdmin() {
        return role == MemberRole.ADMIN;
    }

    private void requireActive() {
        Assert.state(isActive(), "탈퇴한 회원입니다");
    }
}
