package coin.coinzzickmock.domain.shared;

import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UsdtTest {
    @Test
    void 자릿수만_다른_금액은_같은_금액이다() {
        assertThat(usdt("1.0")).isEqualTo(usdt("1.00")).hasSameHashCodeAs(usdt("1.00"));
        assertThat(usdt("0")).isEqualTo(Usdt.ZERO);
    }

    @Test
    void 금액은_소수_8자리에서_반올림한다() {
        assertThat(usdt("0.000000005")).isEqualTo(usdt("0.00000001"));
        assertThat(usdt("0.0000000049")).isEqualTo(Usdt.ZERO);
        assertThat(usdt("-0.000000005")).isEqualTo(usdt("-0.00000001"));
    }

    @Test
    void 수로_나누면_소수_8자리에서_반올림한다() {
        assertThat(usdt("2").divide(new BigDecimal("3"))).isEqualTo(usdt("0.66666667"));
        assertThat(usdt("1").divide(new BigDecimal("3"))).isEqualTo(usdt("0.33333333"));
    }

    @Test
    void 나누어떨어지지_않으면_올림한다() {
        assertThat(usdt("100").divideUp(3)).isEqualTo(usdt("33.33333334"));
        assertThat(usdt("100").divideUp(4)).isEqualTo(usdt("25"));
    }

    @Test
    void 비율을_곱하면_소수_8자리에서_반올림한다() {
        assertThat(usdt("100").multiply(new BigDecimal("0.005"))).isEqualTo(usdt("0.5"));
        assertThat(usdt("0.00000001").multiply(new BigDecimal("0.5"))).isEqualTo(usdt("0.00000001"));
    }

    @Test
    void 더하고_빼고_부호를_바꾼다() {
        assertThat(usdt("3").plus(usdt("-5"))).isEqualTo(usdt("-2"));
        assertThat(usdt("3").minus(usdt("5"))).isEqualTo(usdt("-2"));
        assertThat(usdt("3").negate()).isEqualTo(usdt("-3"));
    }

    @Test
    void 더_큰_금액을_고르고_크기를_비교한다() {
        assertThat(usdt("1").max(usdt("2"))).isEqualTo(usdt("2"));
        assertThat(usdt("2").max(usdt("1"))).isEqualTo(usdt("2"));
        assertThat(usdt("1")).isLessThan(usdt("2"));
    }

    @Test
    void 비율은_소수_8자리에서_반올림한다() {
        assertThat(usdt("2").ratioTo(usdt("3"))).isEqualTo("0.66666667");
        assertThat(usdt("1").ratioTo(usdt("3"))).isEqualTo("0.33333333");
    }

    @Test
    void 부호를_구분한다() {
        assertThat(usdt("1").isPositive()).isTrue();
        assertThat(usdt("1").isNegative()).isFalse();
        assertThat(usdt("1").isZero()).isFalse();
        assertThat(usdt("-1").isPositive()).isFalse();
        assertThat(usdt("-1").isNegative()).isTrue();
        assertThat(Usdt.ZERO.isPositive()).isFalse();
        assertThat(Usdt.ZERO.isNegative()).isFalse();
        assertThat(Usdt.ZERO.isZero()).isTrue();
    }

    @Test
    void 음수가_아니어야_하는_금액을_확인한다() {
        assertThatCode(Usdt.ZERO::requireNotNegative).doesNotThrowAnyException();
        assertThatIllegalArgumentException().isThrownBy(usdt("-0.00000001")::requireNotNegative);
    }
}
