package coin.coinzzickmock.domain.shared;

import jakarta.persistence.Embeddable;
import java.util.regex.Pattern;
import org.springframework.util.Assert;

@Embeddable
public record Email(String address) {
    private static final Pattern FORMAT = Pattern.compile("[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)+");

    public Email {
        Assert.isTrue(address.length() <= 255, "이메일은 255자까지 쓸 수 있습니다");
        Assert.isTrue(FORMAT.matcher(address).matches(), "이메일 형식이 올바르지 않습니다");
    }
}
