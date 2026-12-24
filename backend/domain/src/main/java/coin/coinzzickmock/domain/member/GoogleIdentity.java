package coin.coinzzickmock.domain.member;

import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Email;
import jakarta.persistence.Entity;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.util.Assert;

/** 회원에게 연결된 구글 계정. 회원은 subject로 찾고, email은 참고용이라 본인 확인에 쓰지 않는다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GoogleIdentity extends AbstractEntity {
    private String subject;
    private Email email;

    public static GoogleIdentity of(String subject, Email email) {
        Assert.hasText(subject, "구글 계정의 고유 값은 필수입니다");

        GoogleIdentity identity = new GoogleIdentity();
        identity.subject = subject;
        identity.email = Objects.requireNonNull(email);

        return identity;
    }
}
