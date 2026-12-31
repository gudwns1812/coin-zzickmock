package coin.coinzzickmock.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WhitespaceTest {
    @ParameterizedTest
    @ValueSource(strings = {" ", "\t", "\n", "\u00A0", "\u2007", "\u3000", "\uFEFF"})
    void 앞뒤에_있는_공백은_종류와_상관없이_떼고_가운데는_남긴다(String space) {
        String inside = "가" + space + "나";

        assertThat(Whitespace.strip(space + space + inside + space + space)).isEqualTo(inside);
        assertThat(Whitespace.strip(space + "가")).isEqualTo("가");
        assertThat(Whitespace.strip("가" + space)).isEqualTo("가");
        assertThat(Whitespace.isBlank(space + space)).isTrue();
        assertThat(Whitespace.isBlank(space + "가")).isFalse();
    }

    @Test
    void 빈_글자는_공백뿐인_것으로_본다() {
        assertThat(Whitespace.strip("")).isEmpty();
        assertThat(Whitespace.isBlank("")).isTrue();
    }
}
