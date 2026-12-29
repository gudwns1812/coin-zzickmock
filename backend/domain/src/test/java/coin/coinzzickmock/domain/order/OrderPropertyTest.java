package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static org.assertj.core.api.Assertions.assertThat;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

class OrderPropertyTest {
    private final Market market = MarketFixture.btcUsdt();

    @Property
    void 묶은_돈은_체결될_때_쓰는_증거금과_수수료와_같다(
            @ForAll @IntRange(min = 1, max = 2_000_000) int priceSteps,
            @ForAll @IntRange(min = 1, max = 1000) int quantitySteps,
            @ForAll @IntRange(min = 1, max = 50) int leverage,
            @ForAll PositionSide side) {
        Account account = AccountFixture.account();
        account.changeLeverage(market, leverage);
        CoinPrice price = new CoinPrice(new Usdt(BigDecimal.valueOf(priceSteps, 1)));
        CoinQuantity quantity = new CoinQuantity(BigDecimal.valueOf(quantitySteps, 4));
        Order order = Order.openLimit(account, market, side, OrderSize.ofQuantity(quantity), price, price, WEDNESDAY);
        Usdt reserved = order.reserve();

        order.fillWaiting(price, WEDNESDAY.plusSeconds(1), WEDNESDAY.plusSeconds(1));
        Usdt fee = order.getExecution().fee();
        Position position = Position.open(account, market, side, quantity, price, fee, WEDNESDAY);

        assertThat(position.margin().plus(fee)).isEqualTo(reserved);
    }

    @Property
    void 포지션을_늘릴_때_쓰는_증거금은_묶은_돈을_넘지_않는다(
            @ForAll @IntRange(min = 1, max = 2_000_000) int heldPriceSteps,
            @ForAll @IntRange(min = 1, max = 100_000) int heldSteps,
            @ForAll @IntRange(min = 1, max = 2_000_000) int priceSteps,
            @ForAll @IntRange(min = 1, max = 100_000) int quantitySteps,
            @ForAll @IntRange(min = 1, max = 50) int leverage) {
        Account account = AccountFixture.account();
        account.changeLeverage(market, leverage);
        CoinPrice heldPrice = new CoinPrice(new Usdt(BigDecimal.valueOf(heldPriceSteps, 1)));
        CoinQuantity held = new CoinQuantity(BigDecimal.valueOf(heldSteps, 4));
        CoinPrice price = new CoinPrice(new Usdt(BigDecimal.valueOf(priceSteps, 1)));
        CoinQuantity quantity = new CoinQuantity(BigDecimal.valueOf(quantitySteps, 4));
        Position position = Position.open(
                account, market, PositionSide.LONG, held, heldPrice, Usdt.ZERO, WEDNESDAY);
        Order order = Order.openLimit(
                account, market, PositionSide.LONG, OrderSize.ofQuantity(quantity), price, price, WEDNESDAY);
        Usdt reserved = order.reserve();

        order.fillWaiting(price, WEDNESDAY.plusSeconds(1), WEDNESDAY.plusSeconds(1));
        Usdt fee = order.getExecution().fee();

        assertThat(position.increase(quantity, price, fee).plus(fee)).isLessThanOrEqualTo(reserved);
    }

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
