package coin.coinzzickmock.domain.member;

import coin.coinzzickmock.domain.shared.AbstractEntity;
import jakarta.persistence.Entity;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.util.Assert;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PasswordCredential extends AbstractEntity {
    /** 전각 공백이나 폭이 없는 문자처럼 눈으로 구분하기 어려운 문자도 막는다. */
    private static final Pattern LOGIN_ID_FORMAT = Pattern.compile("[^\\s\\p{Z}\\p{C}]{1,64}");

    private String loginId;
    private String passwordHash;

    static PasswordCredential create(String loginId, String password, PasswordEncoder encoder) {
        Assert.isTrue(LOGIN_ID_FORMAT.matcher(loginId).matches(), "아이디는 공백 없이 1~64자여야 합니다");
        Assert.hasText(password, "비밀번호는 필수입니다");
        Assert.isTrue(password.length() >= 8 && password.length() <= 20, "비밀번호는 8~20자여야 합니다");

        PasswordCredential credential = new PasswordCredential();
        credential.loginId = loginId;
        credential.passwordHash = encoder.encode(password);

        return credential;
    }

    boolean matches(String password, PasswordEncoder encoder) {
        return encoder.matches(password, passwordHash);
    }
}
