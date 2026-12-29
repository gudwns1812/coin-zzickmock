package coin.coinzzickmock.domain.market;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    @ParameterizedTest
    @CsvSource({
            "0.12345, 0.0001, 0.1234", "0.1234, 0.0001, 0.1234", "0.00009, 0.0001, 0",
            "0, 0.0001, 0", "0.12, 0.05, 0.10"})
    void 수량을_단위에_맞게_자른다(BigDecimal value, String step, String expected) {
        assertThat(CoinQuantity.roundDown(value, quantity(step))).isEqualTo(quantity(expected));
    }

    @Test
    void 음수_수량은_자를_수_없다() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CoinQuantity.roundDown(new BigDecimal("-0.00001"), quantity("0.0001")));
    }
}
