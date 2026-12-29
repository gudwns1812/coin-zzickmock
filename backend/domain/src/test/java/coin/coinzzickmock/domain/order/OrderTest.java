package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.order.OrderFixture.size;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.coin.CoinFixture;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.position.CloseReason;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionFixture;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.Usdt;
import java.time.Instant;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrderTest {
    private static final Instant LATER = WEDNESDAY.plusSeconds(60);
    private final Market market = MarketFixture.btcUsdt();
    private final Account account = AccountFixture.account();

    @Test
    void 시장가로_열면_바로_최근_체결가로_체결되고_테이커_수수료를_낸다() {
        Order order = Order.openMarket(account, market, PositionSide.SHORT, size("2"), price("100"), WEDNESDAY);

        assertThat(order.isPending()).isTrue();
        assertThat(order.getExecution()).isNull();
        assertThat(order.getType()).isEqualTo(OrderType.MARKET);
        assertThat(order.getPurpose()).isEqualTo(OrderPurpose.OPEN);
        assertThat(order.getAccount()).isSameAs(account);
        assertThat(order.getMarket()).isSameAs(market);
        assertThat(order.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(order.getPosition()).isNull();
        assertThat(order.getOrderedAt()).isEqualTo(WEDNESDAY);

        order.fillNow(price("100"), LATER);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.isPending()).isFalse();
        assertThat(order.getExecution())
                .isEqualTo(new Execution(price("100"), usdt("0.1"), FeeType.TAKER, LATER));
    }

    @Test
    void 대기하는_여는_주문은_증거금과_메이커_수수료를_묶고_지정가로_체결되면_푼다() {
        Order order = openLimit(PositionSide.LONG, "100");

        assertThat(order.getReservedAmount()).isNull();
        assertThat(order.reserve()).isEqualTo(usdt("10.015"));
        assertThat(order.getReservedAmount()).isEqualTo(usdt("10.015"));

        assertThat(order.fillWaiting(price("99"), LATER, LATER.plusSeconds(1))).contains(usdt("10.015"));

        assertThat(order.getReservedAmount()).isNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.getExecution())
                .isEqualTo(new Execution(price("100"), usdt("0.015"), FeeType.MAKER, LATER.plusSeconds(1)));
    }

    /** 사용 가능 금액 100,000, 10배. 1개에 드는 돈은 100일 때 테이커 10.05, 메이커 10.015이고 90일 때 테이커 9.045이다. */
    @Test
    void 퍼센트로_열면_체결될_가격과_수수료로_수량을_정한다() {
        OrderSize full = OrderSize.ofPercent(100);

        assertThat(Order.openMarket(account, market, PositionSide.LONG, full, price("100"), WEDNESDAY).getQuantity())
                .isEqualTo(quantity("9950.2487"));
        assertThat(openLimit(full, "100", "90").getQuantity()).isEqualTo(quantity("11055.8319"));
        assertThat(openLimit(full, "100", "110").getQuantity()).isEqualTo(quantity("9985.0224"));
    }

    @Test
    void 퍼센트로_열면_이미_쓴_돈을_빼고_계좌의_레버리지로_계산한다() {
        account.reserveForOrder(usdt("50000"));
        account.changeLeverage(market, 20);

        Order order = openLimit(OrderSize.ofPercent(50), "100", "110");

        assertThat(order.getQuantity()).isEqualTo(quantity("4985.0448"));
    }

    @Test
    void 퍼센트로_닫으면_보유_수량을_기준으로_하고_0이면_거절한다() {
        Position position = position(PositionSide.LONG);

        assertThat(Order.closeMarket(position, OrderSize.ofPercent(33), WEDNESDAY).getQuantity())
                .isEqualTo(quantity("0.33"));
        close(position, "0.9999");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.closeMarket(position, OrderSize.ofPercent(50), LATER));
    }

    @Test
    void 묶는_증거금은_계좌의_레버리지를_따른다() {
        account.changeLeverage(market, 20);

        assertThat(openLimit(PositionSide.LONG, "100").reserve()).isEqualTo(usdt("5.015"));
    }

    @Test
    void 지정가를_넣자마자_체결되면_지정가가_아닌_최근_체결가로_체결한다() {
        Order order = openLimit(PositionSide.LONG, "100");

        order.fillNow(price("90"), LATER);

        assertThat(order.getExecution())
                .isEqualTo(new Execution(price("90"), usdt("0.045"), FeeType.TAKER, LATER));
    }

    @ParameterizedTest
    @CsvSource({
            "LONG, true, 99.9, true", "LONG, true, 100, true", "LONG, true, 100.1, false",
            "SHORT, true, 99.9, false", "SHORT, true, 100, true", "SHORT, true, 100.1, true",
            "LONG, false, 99.9, false", "LONG, false, 100, true", "LONG, false, 100.1, true",
            "SHORT, false, 99.9, true", "SHORT, false, 100, true", "SHORT, false, 100.1, false"})
    void 사는_주문은_지정가_이하에서_파는_주문은_지정가_이상에서_체결된다(
            PositionSide side, boolean opening, String tradePrice, boolean executable) {
        Order order = opening
                ? openLimit(side, "100")
                : Order.closeLimit(position(side), size("1"), price("100"), WEDNESDAY);

        assertThat(order.isExecutableAt(price(tradePrice))).isEqualTo(executable);
        if (opening) {
            assertThatIllegalStateException().isThrownBy(() -> order.fillWaiting(price("100"), LATER, LATER))
                    .withMessageContaining("돈을 묶지 않은");
            order.reserve();
        }
        if (!executable) {
            assertThatIllegalStateException()
                    .isThrownBy(() -> order.fillWaiting(price(tradePrice), LATER, LATER))
                    .withMessage("이 가격에는 체결할 수 없습니다");
        }
    }

    @Test
    void 지정가에_닿지_않은_최근_체결가로는_바로_체결할_수_없다() {
        Order order = openLimit(PositionSide.LONG, "100");

        assertThatIllegalStateException().isThrownBy(() -> order.fillNow(price("100.1"), LATER))
                .withMessage("이 가격에는 체결할 수 없습니다");
    }

    @Test
    void 지정가를_정한_뒤에_일어난_체결로만_체결한다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve();
        assertThat(order.getLimitPriceSetAt()).isEqualTo(WEDNESDAY);
        assertThatIllegalStateException()
                .isThrownBy(() -> order.fillWaiting(price("100"), WEDNESDAY, LATER));

        order.changeLimitPrice(price("110"), LATER);
        order.reserve();

        assertThat(order.getLimitPriceSetAt()).isEqualTo(LATER);
        assertThat(order.getOrderedAt()).isEqualTo(WEDNESDAY);
        assertThatIllegalStateException().isThrownBy(() -> order.fillWaiting(price("100"), LATER, LATER));
        order.fillWaiting(price("100"), LATER.plusNanos(1), LATER.plusSeconds(1));
        assertThat(order.getExecution().price()).isEqualTo(price("110"));
    }

    @Test
    void 지정가를_고치면_묶은_돈을_풀고_새_가격으로_다시_묶는다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve();

        assertThat(order.changeLimitPrice(price("200"), LATER)).contains(usdt("10.015"));

        assertThat(order.getReservedAmount()).isNull();
        assertThat(order.getLimitPrice()).isEqualTo(price("200"));
        assertThat(order.reserve()).isEqualTo(usdt("20.03"));
    }

    @Test
    void 취소하면_묶은_돈을_푼다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve();

        assertThat(order.cancel()).contains(usdt("10.015"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getReservedAmount()).isNull();
        assertThat(order.getExecution()).isNull();
    }

    @Test
    void 대기_중이_아닌_주문은_체결하거나_고치거나_취소할_수_없다() {
        Order cancelled = openLimit(PositionSide.LONG, "100");
        cancelled.cancel();
        Order filled = openLimit(PositionSide.LONG, "100");
        filled.fillNow(price("100"), LATER);

        for (Order order : new Order[] {cancelled, filled}) {
            assertNotPending(() -> order.fillNow(price("100"), LATER));
            assertNotPending(() -> order.fillWaiting(price("100"), LATER, LATER));
            assertNotPending(() -> order.changeLimitPrice(price("100"), LATER));
            assertNotPending(order::reserve);
            assertNotPending(order::cancel);
        }
        Order takeProfit = Order.takeProfit(position(PositionSide.LONG), price("110"), null, price("100"), WEDNESDAY);
        takeProfit.cancel();
        assertNotPending(() -> takeProfit.fillTriggered(price("110"), price("110"), LATER));
    }

    @Test
    void 돈은_여는_지정가_주문만_한_번_묶는다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve();

        assertThatIllegalStateException().isThrownBy(order::reserve);
        assertThatIllegalStateException().isThrownBy(() -> order.fillNow(price("100"), LATER))
                .withMessageContaining("기다리는 주문");
        assertThatIllegalStateException().isThrownBy(() ->
                Order.openMarket(account, market, PositionSide.LONG, size("1"), price("100"), WEDNESDAY).reserve());
        assertThatIllegalStateException().isThrownBy(() -> Order.closeLimit(
                position(PositionSide.LONG), size("1"), price("100"), WEDNESDAY).reserve());
    }

    @Test
    void 시장가_주문은_가격을_고치거나_기다렸다가_체결할_수_없다() {
        Order order = Order.openMarket(account, market, PositionSide.LONG, size("1"), price("100"), WEDNESDAY);

        assertThatIllegalStateException().isThrownBy(() -> order.changeLimitPrice(price("100"), LATER));
        assertThatIllegalStateException().isThrownBy(() -> order.fillWaiting(price("100"), LATER, LATER))
                .withMessageContaining("지정가 주문이 아닙니다");
    }

    @Test
    void 중지된_시장에서는_열_수_없지만_닫을_수는_있다() {
        Position position = position(PositionSide.LONG);
        market.suspend();

        assertThatIllegalStateException().isThrownBy(() -> openLimit(PositionSide.LONG, "100"));
        assertThatIllegalStateException().isThrownBy(() ->
                Order.openMarket(account, market, PositionSide.LONG, size("1"), price("100"), WEDNESDAY));
        assertThat(Order.closeMarket(position, size("1"), WEDNESDAY).isPending()).isTrue();
        assertThat(Order.closeLimit(position, size("1"), price("100"), WEDNESDAY).isPending()).isTrue();
        assertThat(trigger(position, true, "110", null).isPending()).isTrue();
        assertThat(trigger(position, false, "90", null).isPending()).isTrue();
        assertThat(Order.liquidate(position, WEDNESDAY).isPending()).isTrue();
    }

    @Test
    void 시장의_단위에_맞지_않는_가격과_수량은_거절한다() {
        Position position = position(PositionSide.LONG);

        assertThatIllegalArgumentException().isThrownBy(() -> openLimit(PositionSide.LONG, "100.01"));
        assertThatIllegalArgumentException().isThrownBy(() ->
                openLimit(PositionSide.LONG, "100").changeLimitPrice(price("100.01"), LATER));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.closeLimit(position, size("1"), price("100.01"), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.takeProfit(position, price("110.01"), null, price("100"), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.openMarket(account, market, PositionSide.LONG, size("1.00001"), price("100"), WEDNESDAY));
    }

    @Test
    void 최소_주문_수량보다_적게_열_수는_없지만_닫을_수는_있다() {
        Market coarse = Market.register(
                CoinFixture.bitcoin(), MarketFixture.info("0.1", "0.0001", "0.001", 50));
        Position position = open(account, coarse, PositionSide.LONG);
        CoinQuantity small = quantity("0.0005");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.openMarket(account, coarse, PositionSide.LONG,
                        OrderSize.ofQuantity(small), price("100"), WEDNESDAY));
        assertThat(Order.closeMarket(position, OrderSize.ofQuantity(small), WEDNESDAY).getQuantity()).isEqualTo(small);
        assertThat(Order.stopLoss(position, price("90"), small, price("100"), WEDNESDAY).getQuantity())
                .isEqualTo(small);
    }

    @Test
    void 닫는_지정가_주문도_바로_체결되면_최근_체결가로_기다리면_지정가로_체결한다() {
        Position position = position(PositionSide.LONG);
        Order waiting = Order.closeLimit(position, size("1"), price("110"), WEDNESDAY);
        assertThat(waiting.changeLimitPrice(price("120"), WEDNESDAY)).isEmpty();

        assertThat(waiting.fillWaiting(price("121"), LATER, LATER)).isEmpty();
        assertThat(waiting.getExecution())
                .isEqualTo(new Execution(price("120"), usdt("0.018"), FeeType.MAKER, LATER));

        Order immediate = Order.closeLimit(position, size("1"), price("110"), WEDNESDAY);
        immediate.fillNow(price("120"), LATER);
        assertThat(immediate.getExecution())
                .isEqualTo(new Execution(price("120"), usdt("0.06"), FeeType.TAKER, LATER));
    }

    @Test
    void 닫는_주문은_포지션을_따르고_보유_수량까지만_닫을_수_있다() {
        Position position = position(PositionSide.SHORT);

        Order order = Order.closeMarket(position, size("1"), WEDNESDAY);

        assertThat(order.getPosition()).isSameAs(position);
        assertThat(order.getAccount()).isSameAs(position.getAccount());
        assertThat(order.getMarket()).isSameAs(market);
        assertThat(order.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(order.getPurpose()).isEqualTo(OrderPurpose.CLOSE);
        assertThat(order.getQuantity()).isEqualTo(quantity("1"));
        CoinQuantity tooMany = quantity("1.0001");
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.closeMarket(position, OrderSize.ofQuantity(tooMany), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.closeLimit(position, OrderSize.ofQuantity(tooMany), price("100"), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.stopLoss(position, price("110"), tooMany, price("100"), WEDNESDAY));
    }

    @Test
    void 닫힌_포지션에는_닫는_주문을_넣을_수_없다() {
        Position position = position(PositionSide.LONG);
        close(position, "1");

        assertThatIllegalStateException().isThrownBy(() -> Order.closeMarket(position, size("1"), LATER));
        assertThatIllegalStateException().isThrownBy(() ->
                Order.takeProfit(position, price("110"), null, price("100"), LATER));
        assertThatIllegalStateException().isThrownBy(() -> Order.liquidate(position, LATER));
    }

    @ParameterizedTest
    @CsvSource({
            "LONG, true, 110, 109.9, 111", "SHORT, true, 90, 90.1, 89",
            "LONG, false, 90, 90.1, 89", "SHORT, false, 110, 109.9, 111"})
    void 익절과_손절은_평가_가격이_정한_가격에_닿으면_최근_체결가로_닫는다(
            PositionSide side, boolean takeProfit, String triggerPrice, String notReached, String passed) {
        Order order = trigger(position(side), takeProfit, triggerPrice, "0.4");

        assertThat(order.isTriggeredAt(price(notReached))).isFalse();
        assertThat(order.isExecutableAt(price(triggerPrice))).isFalse();
        assertThatIllegalStateException()
                .isThrownBy(() -> order.fillTriggered(price(notReached), price("100"), LATER));
        assertThatIllegalStateException().isThrownBy(() -> order.fillNow(price(triggerPrice), LATER));

        assertThat(order.isTriggeredAt(price(triggerPrice))).isTrue();
        order.fillTriggered(price(passed), price("100"), LATER);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.getQuantity()).isEqualTo(quantity("0.4"));
        assertThat(order.getExecution())
                .isEqualTo(new Execution(price("100"), usdt("0.02"), FeeType.TAKER, LATER));
    }

    @Test
    void 이미_도달한_가격으로는_익절과_손절을_걸_수_없다() {
        Position position = position(PositionSide.LONG);

        for (String takeProfit : new String[] {"100", "99"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> trigger(position, true, takeProfit, null));
        }
        for (String stopLoss : new String[] {"100", "101"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> trigger(position, false, stopLoss, null));
        }
    }

    @Test
    void 전부_닫는_손절의_수량은_발동하는_순간_남아_있는_수량이다() {
        Position position = position(PositionSide.LONG);
        Order order = trigger(position, false, "90", null);
        assertThat(order.getQuantity()).isNull();
        assertThat(order.getTrigger()).isEqualTo(new Trigger(TriggerType.STOP_LOSS, price("90"), true));

        close(position, "0.7");
        order.fillTriggered(price("90"), price("90"), LATER);

        assertThat(order.getQuantity()).isEqualTo(quantity("0.3"));
        assertThat(order.getExecution().fee()).isEqualTo(usdt("0.0135"));
    }

    @Test
    void 남은_수량이_익절_수량보다_적으면_남은_만큼만_닫는다() {
        Position position = position(PositionSide.LONG);
        Order order = trigger(position, true, "110", "0.5");
        assertThat(order.getTrigger().closeAll()).isFalse();

        close(position, "0.7");
        order.fillTriggered(price("110"), price("110"), LATER);

        assertThat(order.getQuantity()).isEqualTo(quantity("0.3"));
    }

    @Test
    void 닫힌_포지션의_익절은_체결할_수_없다() {
        Position position = position(PositionSide.LONG);
        Order order = trigger(position, true, "110", null);
        close(position, "1");

        assertThatIllegalStateException()
                .isThrownBy(() -> order.fillTriggered(price("110"), price("110"), LATER))
                .withMessageContaining("이미 닫힌");
    }

    @Test
    void 익절이_아닌_주문은_발동하지_않는다() {
        Order order = openLimit(PositionSide.LONG, "100");

        assertThat(order.isTriggeredAt(price("100"))).isFalse();
    }

    @Test
    void 청산_주문은_포지션_전부를_닫고_취소할_수_없다() {
        Order order = Order.liquidate(position(PositionSide.LONG), WEDNESDAY);

        assertThat(order.getPurpose()).isEqualTo(OrderPurpose.LIQUIDATION);
        assertThat(order.getQuantity()).isEqualTo(quantity("1"));
        assertThatIllegalStateException().isThrownBy(order::cancel);

        order.fillNow(price("50"), LATER);
        assertThat(order.getExecution().price()).isEqualTo(price("50"));
    }

    @Test
    void 닫은_이유는_주문의_종류로_정해진다() {
        Position position = position(PositionSide.LONG);

        assertThat(Order.closeMarket(position, size("1"), WEDNESDAY).closeReason()).isEqualTo(CloseReason.MANUAL);
        assertThat(Order.closeLimit(position, size("1"), price("100"), WEDNESDAY).closeReason())
                .isEqualTo(CloseReason.LIMIT_CLOSE);
        assertThat(trigger(position, true, "110", null).closeReason()).isEqualTo(CloseReason.TAKE_PROFIT);
        assertThat(trigger(position, false, "90", null).closeReason()).isEqualTo(CloseReason.STOP_LOSS);
        assertThat(Order.liquidate(position, WEDNESDAY).closeReason()).isEqualTo(CloseReason.LIQUIDATION);
        assertThatIllegalStateException().isThrownBy(() -> openLimit(PositionSide.LONG, "100").closeReason());
    }

    @Test
    void 체결된_여는_주문에_포지션을_한_번만_연결한다() {
        Order order = openLimit(PositionSide.LONG, "100");
        Position opened = open(account, market, PositionSide.LONG);
        assertThatIllegalStateException().isThrownBy(() -> order.linkPosition(opened));
        order.fillNow(price("100"), LATER);

        order.linkPosition(opened);

        assertThat(order.getPosition()).isSameAs(opened);
        assertThatIllegalStateException().isThrownBy(() -> order.linkPosition(opened));
        Order closing = Order.closeMarket(opened, size("1"), WEDNESDAY);
        closing.fillNow(price("100"), LATER);
        assertThatIllegalStateException().isThrownBy(() -> closing.linkPosition(opened))
                .withMessageContaining("여는 주문에만");
    }

    @Test
    void 계좌나_시장이나_방향이_다른_포지션은_연결할_수_없다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.fillNow(price("100"), LATER);
        Market another = Market.register(CoinFixture.bitcoin(), MarketFixture.btcUsdtInfo());

        for (Position wrong : new Position[] {
                open(AccountFixture.account(), market, PositionSide.LONG),
                open(account, another, PositionSide.LONG),
                open(account, market, PositionSide.SHORT)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> order.linkPosition(wrong));
        }
    }

    private Order openLimit(PositionSide side, String limitPrice) {
        return Order.openLimit(account, market, side, size("1"), price(limitPrice), price("100"), WEDNESDAY);
    }

    private Order openLimit(OrderSize size, String limitPrice, String lastPrice) {
        return Order.openLimit(
                account, market, PositionSide.LONG, size, price(limitPrice), price(lastPrice), WEDNESDAY);
    }

    private static Position open(Account account, Market market, PositionSide side) {
        return Position.open(account, market, side, quantity("1"), price("100"), Usdt.ZERO, WEDNESDAY);
    }

    private Position position(PositionSide side) {
        return PositionFixture.position(market, side, MarginMode.CROSS, 10, "1", "100");
    }

    private static Order trigger(
            Position position, boolean takeProfit, String triggerPrice, @Nullable String quantity) {
        CoinPrice markPrice = price("100");
        CoinQuantity amount = quantity == null ? null : quantity(quantity);
        return takeProfit
                ? Order.takeProfit(position, price(triggerPrice), amount, markPrice, WEDNESDAY)
                : Order.stopLoss(position, price(triggerPrice), amount, markPrice, WEDNESDAY);
    }

    private static void close(Position position, String quantity) {
        position.reduce(quantity(quantity), price("100"), Usdt.ZERO, CloseReason.MANUAL, LATER);
    }

    private static void assertNotPending(ThrowingCallable action) {
        assertThatIllegalStateException().isThrownBy(action).withMessage("대기 중인 주문이 아닙니다");
    }
}
