package coin.coinzzickmock.domain.market;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class CoinQuantityTest {
    @Test
    void 수량은_0일_수_있지만_음수일_수_없다() {
        assertThat(quantity("0")).isEqualTo(CoinQuantity.ZERO);
        assertThatIllegalArgumentException().isThrownBy(() -> quantity("-0.00000001"));
    }

    @Test
    void 소수_8자리에서_반올림하고_자릿수만_다르면_같은_수량이다() {
        assertThat(quantity("0.123456785")).isEqualTo(quantity("0.12345679"));
        assertThat(quantity("1.0")).isEqualTo(quantity("1.00"));
    }

    @Test
    void 더하고_뺄_수_있지만_가진_것보다_많이_뺄_수_없다() {
        assertThat(quantity("1").plus(quantity("2"))).isEqualTo(quantity("3"));
        assertThat(quantity("3").minus(quantity("2"))).isEqualTo(quantity("1"));
        assertThatIllegalArgumentException().isThrownBy(() -> quantity("1").minus(quantity("2")));
    }

    @Test
    void 크기를_비교하고_0인지_확인한다() {
        assertThat(quantity("1")).isLessThan(quantity("2"));
        assertThat(CoinQuantity.ZERO.isZero()).isTrue();
        assertThat(quantity("0.00000001").isZero()).isFalse();
    }
}
