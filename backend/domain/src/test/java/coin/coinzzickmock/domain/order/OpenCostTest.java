package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.position.PositionSide;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class OpenCostTest {
    private static final CoinQuantity ONE = quantity("1");

    @ParameterizedTest
    @CsvSource({
            "LONG, 99.9, 99.9, TAKER", "LONG, 100, 100, TAKER", "LONG, 100.1, 100, MAKER",
            "SHORT, 99.9, 100, MAKER", "SHORT, 100, 100, TAKER", "SHORT, 100.1, 100.1, TAKER"})
    void 바로_체결될_지정가는_최근_체결가와_테이커로_기다릴_지정가는_지정가와_메이커로_계산한다(
            PositionSide side, String lastPrice, String expectedPrice, FeeType feeType) {
        assertThat(OpenCost.of(side, price("100"), price(lastPrice), 10))
                .isEqualTo(new OpenCost(price(expectedPrice), 10, feeType));
    }

    @ParameterizedTest
    @EnumSource(PositionSide.class)
    void 지정가가_없으면_최근_체결가와_테이커로_계산한다(PositionSide side) {
        assertThat(OpenCost.of(side, null, price("100"), 10))
                .isEqualTo(new OpenCost(price("100"), 10, FeeType.TAKER));
    }

    @Test
    void 증거금과_수수료를_더하고_증거금은_레버리지를_따른다() {
        assertThat(new OpenCost(price("100"), 10, FeeType.TAKER).of(ONE)).isEqualTo(usdt("10.05"));
        assertThat(new OpenCost(price("100"), 10, FeeType.MAKER).of(ONE)).isEqualTo(usdt("10.015"));
        assertThat(new OpenCost(price("100"), 20, FeeType.MAKER).of(ONE)).isEqualTo(usdt("5.015"));
    }

    @Test
    void 레버리지가_1배보다_낮으면_계산하지_않는다() {
        assertThat(new OpenCost(price("100"), 1, FeeType.MAKER).of(ONE)).isEqualTo(usdt("100.015"));
        assertThatIllegalArgumentException().isThrownBy(() -> new OpenCost(price("100"), 0, FeeType.MAKER));
        assertThatIllegalArgumentException().isThrownBy(() -> new OpenCost(price("100"), -10, FeeType.TAKER));
    }

    /** 1개에 드는 돈은 100일 때 테이커 10.05, 메이커 10.015이고 90일 때 테이커 9.045이다. */
    @ParameterizedTest
    @CsvSource({"90, 11055.8319", "100, 9950.2487", "110, 9985.0224"})
    void 퍼센트로_여는_지정가는_체결될_가격과_수수료로_수량을_정한다(String lastPrice, String expected) {
        OpenCost cost = OpenCost.of(PositionSide.LONG, price("100"), price(lastPrice), 10);

        assertThat(OrderSize.ofPercent(100).toOpenQuantity(usdt("100000"), cost, quantity("0.0001")))
                .isEqualTo(quantity(expected));
    }
}
