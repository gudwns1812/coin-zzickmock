package coin.coinzzickmock.domain.market;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CoinPriceTest {
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void 가격은_0보다_커야_한다(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> price(value));
    }

    @Test
    void 소수_8자리에서_반올림하고_자릿수만_다르면_같은_가격이다() {
        assertThat(price("0.123456785")).isEqualTo(price("0.12345679"));
        assertThat(price("1.0")).isEqualTo(price("1.00"));
    }

    @Test
    void 평균_가격은_소수_8자리에서_반올림한다() {
        assertThat(CoinPrice.average(usdt("302"), quantity("3"))).isEqualTo(price("100.66666667"));
        assertThat(CoinPrice.average(usdt("301"), quantity("3"))).isEqualTo(price("100.33333333"));
    }

    @Test
    void 수량을_곱하면_금액이_된다() {
        assertThat(price("100.1").multiply(quantity("0.0003"))).isEqualTo(usdt("0.03003"));
    }
}
