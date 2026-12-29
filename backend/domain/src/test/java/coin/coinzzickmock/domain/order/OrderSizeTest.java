package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import coin.coinzzickmock.domain.account.InsufficientBalanceException;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.shared.Usdt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrderSizeTest {
    private static final CoinQuantity STEP = quantity("0.0001");
    private static final CoinQuantity HELD = quantity("1");

    @Test
    void 수량으로_정하면_계산하지_않고_그대로_쓴다() {
        OrderSize size = OrderSize.ofQuantity(quantity("0.3"));

        assertThat(size.toOpenQuantity(Usdt.ZERO, new OpenCost(price("100"), 10, FeeType.TAKER), STEP))
                .isEqualTo(quantity("0.3"));
        assertThat(size.toCloseQuantity(HELD, STEP)).isEqualTo(quantity("0.3"));
    }

    /** 1개에 드는 돈: 증거금 10 + 수수료 0.05(테이커) 또는 0.015(메이커) */
    @ParameterizedTest
    @CsvSource({
            "100, 10.05, TAKER, 1", "100, 10.04999999, TAKER, 0.9999",
            "50, 20.1, TAKER, 1", "100, 10.015, MAKER, 1", "1, 0.0001, TAKER, 0"})
    void 여는_퍼센트는_증거금과_수수료를_합쳐_쓸_돈을_넘지_않게_수량_단위로_자른다(
            int percent, String available, FeeType feeType, String expected) {
        assertThat(OrderSize.ofPercent(percent)
                .toOpenQuantity(usdt(available), new OpenCost(price("100"), 10, feeType), STEP))
                .isEqualTo(quantity(expected));
    }

    /** 0.0001개에 드는 돈은 0.00000335이다. 반올림을 빼고 나누기만 하면 0.00000334으로도 살 수 있다고 나온다. */
    @Test
    void 반올림_때문에_쓸_돈을_넘으면_한_단위_줄인다() {
        OrderSize size = OrderSize.ofPercent(100);

        assertThat(size.toOpenQuantity(usdt("0.00000335"), new OpenCost(price("0.1"), 3, FeeType.TAKER), STEP))
                .isEqualTo(quantity("0.0001"));
        assertThat(size.toOpenQuantity(usdt("0.00000334"), new OpenCost(price("0.1"), 3, FeeType.TAKER), STEP))
                .isEqualTo(quantity("0.0000"));
    }

    @Test
    void 사용_가능_금액이_없으면_퍼센트로_열_수_없다() {
        for (String available : new String[] {"0", "-1"}) {
            assertThatThrownBy(() -> OrderSize.ofPercent(10)
                    .toOpenQuantity(usdt(available), new OpenCost(price("100"), 10, FeeType.TAKER), STEP))
                    .isInstanceOf(InsufficientBalanceException.class);
        }
    }

    @Test
    void 닫는_퍼센트는_보유_수량이_기준이고_전부_닫으면_남지_않는다() {
        assertThat(OrderSize.ofPercent(33).toCloseQuantity(HELD, STEP)).isEqualTo(quantity("0.33"));

        CoinQuantity small = quantity("0.0003");
        assertThat(OrderSize.ofPercent(100).toCloseQuantity(small, STEP)).isEqualTo(small);
        assertThat(OrderSize.ofPercent(50).toCloseQuantity(small, STEP)).isEqualTo(quantity("0.0001"));
        assertThat(OrderSize.ofPercent(1).toCloseQuantity(small, STEP)).isEqualTo(CoinQuantity.ZERO);
    }

    @Test
    void 퍼센트는_1부터_100까지이고_수량과_퍼센트_중_하나만_정한다() {
        assertThat(OrderSize.ofPercent(1).percent()).isEqualTo(1);
        assertThat(OrderSize.ofPercent(100).percent()).isEqualTo(100);
        assertThatIllegalArgumentException().isThrownBy(() -> OrderSize.ofPercent(0));
        assertThatIllegalArgumentException().isThrownBy(() -> OrderSize.ofPercent(101));
        assertThatIllegalArgumentException().isThrownBy(() -> new OrderSize(null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new OrderSize(quantity("1"), 1));
    }
}
