package coin.coinzzickmock.domain.execution;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.order.FeeType;
import coin.coinzzickmock.domain.order.OpenCost;
import coin.coinzzickmock.domain.order.Order;
import coin.coinzzickmock.domain.order.OrderSize;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionFixture;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

class ExecutionPropertyTest {
    private static final Instant LATER = WEDNESDAY.plusSeconds(1);
    private final Market market = MarketFixture.btcUsdt();

    @Property
    void 한_포지션의_체결을_모두_더하면_포지션의_확정_손익과_수수료와_같다(
            @ForAll @Size(max = 10) List<@IntRange(min = 1, max = 300) Integer> quantitySteps,
            @ForAll @IntRange(min = 1, max = 10_000) int firstPriceSteps,
            @ForAll @IntRange(min = 1, max = 1_000) int priceGap,
            @ForAll PositionSide side,
            @ForAll MarginMode marginMode,
            @ForAll boolean liquidated) {
        Position position = PositionFixture.position(market, side, marginMode, 7, "0.03", "333.3");
        List<Execution> opened = new ArrayList<>();
        List<Execution> closed = new ArrayList<>();

        for (int i = 0; i < quantitySteps.size(); i++) {
            CoinQuantity quantity = new CoinQuantity(BigDecimal.valueOf(quantitySteps.get(i), 4));
            CoinPrice price = price(firstPriceSteps + priceGap * i);
            opened.add(open(position, quantity, price));
            closed.add(close(position, closeMarket(position, OrderSize.ofQuantity(quantity), price), price));
        }

        CoinPrice lastPrice = price(firstPriceSteps);
        Order last = liquidated
                ? Order.liquidate(position, WEDNESDAY)
                : closeMarket(position, OrderSize.ofPercent(100), lastPrice);
        closed.add(close(position, last, lastPrice));

        assertThat(position.isOpen()).isFalse();
        assertThat(position.getRealizedPnl()).isEqualTo(sum(closed.stream().map(Execution::getPnl).toList()));
        assertThat(position.getHistory().getOpenFee()).isEqualTo(sum(opened.stream().map(Execution::getFee).toList()));
        assertThat(position.getHistory().getCloseFee()).isEqualTo(sum(closed.stream().map(Execution::getFee).toList()));
    }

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
        Order order = Order.open(account, market, side, quantity, price, WEDNESDAY);
        Usdt reserved = new OpenCost(price, leverage, FeeType.MAKER).of(quantity);
        order.reserve(reserved);

        order.fillWaiting(price, LATER);
        Usdt fee = FeeType.MAKER.feeOf(price, quantity);
        Position position = Position.open(account, market, side, quantity, price, fee, WEDNESDAY);

        assertThat(Execution.ofWaiting(order, position, LATER).getFee()).isEqualTo(fee);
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
        Order order = Order.open(account, market, PositionSide.LONG, quantity, price, WEDNESDAY);
        Usdt reserved = new OpenCost(price, leverage, FeeType.MAKER).of(quantity);
        order.reserve(reserved);

        order.fillWaiting(price, LATER);
        Usdt fee = FeeType.MAKER.feeOf(price, quantity);

        Usdt margin = position.increase(quantity, price, fee);

        assertThat(Execution.ofWaiting(order, position, LATER).getFee()).isEqualTo(fee);
        assertThat(margin.plus(fee)).isLessThanOrEqualTo(reserved);
    }

    private Execution open(Position position, CoinQuantity quantity, CoinPrice price) {
        Order order = Order.open(position.getAccount(), market, position.getSide(), quantity, null, WEDNESDAY);
        order.fillNow(price);
        position.increase(quantity, price, FeeType.TAKER.feeOf(price, quantity));

        return Execution.ofImmediate(order, position, price, WEDNESDAY);
    }

    private static Order closeMarket(Position position, OrderSize size, CoinPrice price) {
        Order order = Order.close(position, size, null, WEDNESDAY);
        order.fillNow(price);

        return order;
    }

    private static Execution close(Position position, Order order, CoinPrice price) {
        Execution execution = Execution.ofImmediate(order, position, price, WEDNESDAY);
        position.reduce(execution.getQuantity(), price, execution.getFee(), order.closeReason(), WEDNESDAY);

        return execution;
    }

    private static CoinPrice price(int steps) {
        return new CoinPrice(new Usdt(BigDecimal.valueOf(steps, 1)));
    }

    private static Usdt sum(List<Usdt> amounts) {
        return amounts.stream().reduce(Usdt.ZERO, Usdt::plus);
    }
}
