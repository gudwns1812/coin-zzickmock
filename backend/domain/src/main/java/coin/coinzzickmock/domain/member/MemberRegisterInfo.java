package coin.coinzzickmock.domain.member;

import coin.coinzzickmock.domain.shared.Email;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.util.Assert;

public record MemberRegisterInfo(String name, String nickname, Email email, String phoneNumber) {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern NICKNAME_FORMAT = Pattern.compile("[\\p{L}\\p{N} _-]+");

    public MemberRegisterInfo {
        Assert.hasText(name, "이름은 필수입니다");
        Assert.isTrue(name.length() <= 100, "이름은 100자까지 쓸 수 있습니다");

        Objects.requireNonNull(email);

        Assert.hasText(phoneNumber, "전화번호는 필수입니다");
        Assert.isTrue(phoneNumber.length() <= 30, "전화번호는 30자까지 쓸 수 있습니다");

        nickname = WHITESPACE.matcher(nickname.strip()).replaceAll(" ");
        int length = nickname.codePointCount(0, nickname.length());
        Assert.isTrue(length >= 2 && length <= 30, "닉네임은 2~30자여야 합니다");
        Assert.isTrue(NICKNAME_FORMAT.matcher(nickname).matches(), "닉네임에는 문자, 숫자, 공백, _, -만 쓸 수 있습니다");
        Assert.isTrue(nickname.codePoints().anyMatch(Character::isLetterOrDigit), "닉네임에는 문자나 숫자가 있어야 합니다");
    }
}
