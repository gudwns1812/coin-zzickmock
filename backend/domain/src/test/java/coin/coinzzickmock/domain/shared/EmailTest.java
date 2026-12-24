package coin.coinzzickmock.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EmailTest {
    @ParameterizedTest
    @ValueSource(strings = {"user@example.com", "first.last+tag@mail.example.co.kr"})
    void 올바른_형식의_이메일을_만든다(String address) {
        assertThat(new Email(address).address()).isEqualTo(address);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "user", "@example.com", "user@", "user@example", "user@example.", "user@.com",
            "us er@example.com", "user@@example.com", "user@example..com"})
    void 형식이_틀린_이메일은_거절한다(String address) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Email(address));
    }

    @Test
    void 이메일은_255자까지_쓸_수_있다() {
        String longest = "a".repeat(243) + "@example.com";

        assertThat(new Email(longest).address()).hasSize(255);
        assertThatIllegalArgumentException().isThrownBy(() -> new Email("a" + longest));
    }
}
