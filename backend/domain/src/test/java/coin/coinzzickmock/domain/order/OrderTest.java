package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.order.OrderFixture.size;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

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
    private static final Usdt RESERVED = usdt("10.015");

    private final Market market = MarketFixture.btcUsdt();
    private final Account account = AccountFixture.account();

    @Test
    void 시장가_주문은_바로_체결된다() {
        Order order = Order.open(account, market, PositionSide.SHORT, quantity("2"), null, WEDNESDAY);

        assertThat(order.isPending()).isTrue();
        assertThat(order.getLimitPrice()).isNull();
        assertThat(order.getPurpose()).isEqualTo(OrderPurpose.OPEN);
        assertThat(order.getAccount()).isSameAs(account);
        assertThat(order.getMarket()).isSameAs(market);
        assertThat(order.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(order.getQuantity()).isEqualTo(quantity("2"));
        assertThat(order.getOrderedAt()).isEqualTo(WEDNESDAY);

        order.fillNow(price("100"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.isPending()).isFalse();
    }

    @Test
    void 대기하는_여는_주문은_정한_금액을_묶고_체결되면_푼다() {
        Order order = openLimit(PositionSide.LONG, "100");
        assertThat(order.getReservedAmount()).isNull();

        order.reserve(RESERVED);

        assertThat(order.getReservedAmount()).isEqualTo(RESERVED);
        assertThat(order.fillWaiting(price("99"), LATER)).contains(RESERVED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.getReservedAmount()).isNull();
    }

    @Test
    void 퍼센트로_닫으면_보유_수량을_기준으로_하고_0이면_거절한다() {
        Position position = position(PositionSide.LONG);

        assertThat(Order.close(position, OrderSize.ofPercent(33), null, WEDNESDAY).getQuantity())
                .isEqualTo(quantity("0.33"));
        close(position, "0.9999");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.close(position, OrderSize.ofPercent(50), null, LATER));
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
                : Order.close(position(side), size("1"), price("100"), WEDNESDAY);

        assertThat(order.isExecutableAt(price(tradePrice))).isEqualTo(executable);
        if (opening) {
            assertThatIllegalStateException().isThrownBy(() -> order.fillWaiting(price("100"), LATER))
                    .withMessageContaining("돈을 묶지 않은");
            order.reserve(RESERVED);
        }
        if (!executable) {
            assertThatIllegalStateException()
                    .isThrownBy(() -> order.fillWaiting(price(tradePrice), LATER))
                    .withMessage("이 가격에는 체결할 수 없습니다");
        }
    }

    @Test
    void 지정가에_닿지_않은_최근_체결가로는_바로_체결할_수_없다() {
        Order order = openLimit(PositionSide.LONG, "100");

        assertThatIllegalStateException().isThrownBy(() -> order.fillNow(price("100.1")))
                .withMessage("이 가격에는 체결할 수 없습니다");
    }

    @Test
    void 지정가를_정한_뒤에_일어난_체결로만_체결한다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve(RESERVED);
        assertThat(order.getLimitPriceSetAt()).isEqualTo(WEDNESDAY);
        assertThatIllegalStateException()
                .isThrownBy(() -> order.fillWaiting(price("100"), WEDNESDAY));

        order.changeLimitPrice(price("110"), LATER);
        order.reserve(RESERVED);

        assertThat(order.getLimitPriceSetAt()).isEqualTo(LATER);
        assertThat(order.getOrderedAt()).isEqualTo(WEDNESDAY);
        assertThatIllegalStateException().isThrownBy(() -> order.fillWaiting(price("100"), LATER));
        order.fillWaiting(price("100"), LATER.plusNanos(1));
        assertThat(order.isPending()).isFalse();
    }

    @Test
    void 지정가를_고치면_묶은_돈을_풀고_다시_묶을_수_있다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve(RESERVED);

        assertThat(order.changeLimitPrice(price("200"), LATER)).contains(RESERVED);

        assertThat(order.getReservedAmount()).isNull();
        assertThat(order.getLimitPrice()).isEqualTo(price("200"));
        order.reserve(usdt("20.03"));
        assertThat(order.getReservedAmount()).isEqualTo(usdt("20.03"));
    }

    @Test
    void 닫는_주문은_고치거나_체결해도_풀_돈이_없다() {
        Order order = Order.close(position(PositionSide.LONG), size("1"), price("110"), WEDNESDAY);

        assertThat(order.changeLimitPrice(price("120"), WEDNESDAY)).isEmpty();
        assertThat(order.fillWaiting(price("121"), LATER)).isEmpty();
    }

    @Test
    void 취소하면_묶은_돈을_풀고_이유와_일시를_남긴다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve(RESERVED);
        assertThat(order.getCancellation()).isNull();

        assertThat(order.cancel(CancelReason.INSUFFICIENT_BALANCE, LATER)).contains(RESERVED);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getReservedAmount()).isNull();
        assertThat(order.getCancellation())
                .isEqualTo(new Cancellation(CancelReason.INSUFFICIENT_BALANCE, LATER));
    }

    @Test
    void 이유나_일시_없이는_취소할_수_없고_주문은_그대로_기다린다() {
        Order order = openLimit(PositionSide.LONG, "100");
        order.reserve(RESERVED);

        assertThatNullPointerException().isThrownBy(() -> order.cancel(null, LATER));
        assertThatNullPointerException().isThrownBy(() -> order.cancel(CancelReason.MANUAL, null));

        assertThat(order.isPending()).isTrue();
        assertThat(order.getReservedAmount()).isEqualTo(RESERVED);
    }

    @Test
    void 대기_중이_아닌_주문은_체결하거나_고치거나_취소할_수_없다() {
        Order cancelled = openLimit(PositionSide.LONG, "100");
        cancelled.cancel(CancelReason.MANUAL, LATER);
        Order filled = openLimit(PositionSide.LONG, "100");
        filled.fillNow(price("100"));

        for (Order order : new Order[] {cancelled, filled}) {
            assertNotPending(() -> order.fillNow(price("100")));
            assertNotPending(() -> order.fillWaiting(price("100"), LATER));
            assertNotPending(() -> order.changeLimitPrice(price("100"), LATER));
            assertNotPending(() -> order.reserve(RESERVED));
            assertNotPending(() -> order.cancel(CancelReason.MANUAL, LATER));
        }
        Order takeProfit = Order.takeProfit(position(PositionSide.LONG), price("110"), null, price("100"), WEDNESDAY);
        takeProfit.cancel(CancelReason.MANUAL, LATER);
        assertNotPending(() -> takeProfit.fillTriggered(price("110")));
    }

    @Test
    void 돈은_여는_지정가_주문만_한_번_묶는다() {
        Order order = openLimit(PositionSide.LONG, "100");
        assertThatIllegalArgumentException().isThrownBy(() -> order.reserve(Usdt.ZERO));
        order.reserve(RESERVED);

        assertThatIllegalStateException().isThrownBy(() -> order.reserve(RESERVED));
        assertThatIllegalStateException().isThrownBy(() -> order.fillNow(price("100")))
                .withMessageContaining("기다리는 주문");
        assertThatIllegalStateException().isThrownBy(() ->
                Order.open(account, market, PositionSide.LONG, quantity("1"), null, WEDNESDAY).reserve(RESERVED));
        assertThatIllegalStateException().isThrownBy(() -> Order.close(
                position(PositionSide.LONG), size("1"), price("100"), WEDNESDAY).reserve(RESERVED));
    }

    @Test
    void 시장가_주문은_가격을_고치거나_기다렸다가_체결할_수_없다() {
        Order order = Order.open(account, market, PositionSide.LONG, quantity("1"), null, WEDNESDAY);

        assertThatIllegalStateException().isThrownBy(() -> order.changeLimitPrice(price("100"), LATER));
        assertThatIllegalStateException().isThrownBy(() -> order.fillWaiting(price("100"), LATER))
                .withMessageContaining("지정가 주문이 아닙니다");
    }

    @Test
    void 중지된_시장에서는_열_수_없지만_닫을_수는_있다() {
        Position position = position(PositionSide.LONG);
        market.suspend();

        assertThatIllegalStateException().isThrownBy(() -> openLimit(PositionSide.LONG, "100"));
        assertThatIllegalStateException().isThrownBy(() ->
                Order.open(account, market, PositionSide.LONG, quantity("1"), null, WEDNESDAY));
        assertThat(Order.close(position, size("1"), null, WEDNESDAY).isPending()).isTrue();
        assertThat(Order.close(position, size("1"), price("100"), WEDNESDAY).isPending()).isTrue();
        assertThat(trigger(position, true, "110", null).isPending()).isTrue();
        assertThat(trigger(position, false, "90", null).isPending()).isTrue();
        assertThat(Order.liquidate(position, WEDNESDAY).getStatus()).isEqualTo(OrderStatus.FILLED);
    }

    @Test
    void 시장의_단위에_맞지_않는_가격과_수량은_거절한다() {
        Position position = position(PositionSide.LONG);

        assertThatIllegalArgumentException().isThrownBy(() -> openLimit(PositionSide.LONG, "100.01"));
        assertThatIllegalArgumentException().isThrownBy(() ->
                openLimit(PositionSide.LONG, "100").changeLimitPrice(price("100.01"), LATER));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.close(position, size("1"), price("100.01"), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.takeProfit(position, price("110.01"), null, price("100"), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.open(account, market, PositionSide.LONG, quantity("1.00001"), null, WEDNESDAY));
    }

    @Test
    void 최소_주문_수량보다_적게_열_수는_없지만_닫을_수는_있다() {
        Market coarse = Market.register(
                CoinFixture.bitcoin(), MarketFixture.info("0.1", "0.0001", "0.001", 50));
        Position position = open(account, coarse, PositionSide.LONG);
        CoinQuantity small = quantity("0.0005");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Order.open(account, coarse, PositionSide.LONG, small, null, WEDNESDAY));
        assertThat(Order.close(position, OrderSize.ofQuantity(small), null, WEDNESDAY).getQuantity()).isEqualTo(small);
        assertThat(Order.stopLoss(position, price("90"), small, price("100"), WEDNESDAY).getQuantity())
                .isEqualTo(small);
    }

    @Test
    void 닫는_주문은_포지션을_따르고_보유_수량까지만_닫을_수_있다() {
        Position position = position(PositionSide.SHORT);

        Order order = Order.close(position, size("1"), null, WEDNESDAY);

        assertThat(order.getAccount()).isSameAs(position.getAccount());
        assertThat(order.getMarket()).isSameAs(market);
        assertThat(order.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(order.getPurpose()).isEqualTo(OrderPurpose.CLOSE);
        assertThat(order.getQuantity()).isEqualTo(quantity("1"));
        CoinQuantity tooMany = quantity("1.0001");
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.close(position, OrderSize.ofQuantity(tooMany), null, WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.close(position, OrderSize.ofQuantity(tooMany), price("100"), WEDNESDAY));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Order.stopLoss(position, price("110"), tooMany, price("100"), WEDNESDAY));
    }

    @Test
    void 닫힌_포지션에는_닫는_주문을_넣을_수_없다() {
        Position position = position(PositionSide.LONG);
        close(position, "1");

        assertThatIllegalStateException().isThrownBy(() -> Order.close(position, size("1"), null, LATER));
        assertThatIllegalStateException().isThrownBy(() ->
                Order.takeProfit(position, price("110"), null, price("100"), LATER));
        assertThatIllegalStateException().isThrownBy(() -> Order.liquidate(position, LATER));
    }

    @ParameterizedTest
    @CsvSource({
            "LONG, true, 110, 109.9, 111", "SHORT, true, 90, 90.1, 89",
            "LONG, false, 90, 90.1, 89", "SHORT, false, 110, 109.9, 111"})
    void 익절과_손절은_평가_가격이_정한_가격에_닿으면_체결되고_주문_수량은_그대로다(
            PositionSide side, boolean takeProfit, String triggerPrice, String notReached, String passed) {
        Order order = trigger(position(side), takeProfit, triggerPrice, "0.4");

        assertThat(order.isTriggeredAt(price(notReached))).isFalse();
        assertThat(order.isExecutableAt(price(triggerPrice))).isFalse();
        assertThatIllegalStateException()
                .isThrownBy(() -> order.fillTriggered(price(notReached)));
        assertThatIllegalStateException().isThrownBy(() -> order.fillNow(price(triggerPrice)));

        assertThat(order.isTriggeredAt(price(triggerPrice))).isTrue();
        order.fillTriggered(price(passed));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.getQuantity()).isEqualTo(quantity("0.4"));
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
    void 익절과_손절은_전부_닫을_때만_수량이_없다() {
        Position position = position(PositionSide.LONG);
        Order all = trigger(position, false, "90", null);

        assertThat(all.getQuantity()).isNull();
        assertThat(all.getTrigger()).isEqualTo(new Trigger(TriggerType.STOP_LOSS, price("90")));
        assertThat(trigger(position, true, "110", "0.5").getQuantity()).isEqualTo(quantity("0.5"));
    }

    @Test
    void 익절이_아닌_주문은_발동하지_않는다() {
        Order order = openLimit(PositionSide.LONG, "100");

        assertThat(order.isTriggeredAt(price("100"))).isFalse();
    }

    @Test
    void 청산_주문은_포지션_전부를_닫고_만들_때부터_체결되어_있다() {
        Position position = position(PositionSide.SHORT);

        Order order = Order.liquidate(position, WEDNESDAY);

        assertThat(order.getPurpose()).isEqualTo(OrderPurpose.LIQUIDATION);
        assertThat(order.isOpening()).isFalse();
        assertThat(order.getAccount()).isSameAs(position.getAccount());
        assertThat(order.getMarket()).isSameAs(market);
        assertThat(order.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(order.getQuantity()).isEqualTo(quantity("1"));
        assertThat(order.getOrderedAt()).isEqualTo(WEDNESDAY);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertNotPending(() -> order.fillNow(price("50")));
        assertNotPending(() -> order.cancel(CancelReason.MANUAL, LATER));
    }

    @Test
    void 닫은_이유는_주문의_종류로_정해진다() {
        Position position = position(PositionSide.LONG);

        assertThat(Order.close(position, size("1"), null, WEDNESDAY).closeReason()).isEqualTo(CloseReason.MANUAL);
        assertThat(Order.close(position, size("1"), price("100"), WEDNESDAY).closeReason())
                .isEqualTo(CloseReason.LIMIT_CLOSE);
        assertThat(trigger(position, true, "110", null).closeReason()).isEqualTo(CloseReason.TAKE_PROFIT);
        assertThat(trigger(position, false, "90", null).closeReason()).isEqualTo(CloseReason.STOP_LOSS);
        assertThat(Order.liquidate(position, WEDNESDAY).closeReason()).isEqualTo(CloseReason.LIQUIDATION);
        assertThatIllegalStateException().isThrownBy(() -> openLimit(PositionSide.LONG, "100").closeReason());
    }

    private Order openLimit(PositionSide side, String limitPrice) {
        return Order.open(account, market, side, quantity("1"), price(limitPrice), WEDNESDAY);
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
