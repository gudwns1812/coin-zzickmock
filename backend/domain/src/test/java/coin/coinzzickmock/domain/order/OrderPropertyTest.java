package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static org.assertj.core.api.Assertions.assertThat;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

class OrderPropertyTest {
    private final Market market = MarketFixture.btcUsdt();

    @Property
    void 퍼센트로_계산한_수량은_쓸_돈을_넘지_않고_두_단위_이상_남기지_않는다(
            @ForAll @IntRange(min = 1, max = 2_000_000) int priceSteps,
            @ForAll @IntRange(min = 1, max = 100_000_000) int cents,
            @ForAll @IntRange(min = 1, max = 50) int leverage,
            @ForAll FeeType feeType) {
        CoinPrice price = new CoinPrice(new Usdt(BigDecimal.valueOf(priceSteps, 1)));
        OpenCost cost = new OpenCost(price, leverage, feeType);
        Usdt available = new Usdt(BigDecimal.valueOf(cents, 2));

        CoinQuantity quantity = OrderSize.ofPercent(100).toOpenQuantity(available, cost, market.getQuantityStep());

        assertThat(cost.of(quantity)).isLessThanOrEqualTo(available);
        assertThat(cost.of(quantity.plus(quantity("0.0002")))).isGreaterThan(available);
    }
}
