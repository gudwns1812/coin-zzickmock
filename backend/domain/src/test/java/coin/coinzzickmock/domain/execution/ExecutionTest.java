package coin.coinzzickmock.domain.execution;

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
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.order.CancelReason;
import coin.coinzzickmock.domain.order.FeeType;
import coin.coinzzickmock.domain.order.Order;
import coin.coinzzickmock.domain.position.CloseReason;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionFixture;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.Usdt;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ExecutionTest {
    private static final Instant LATER = WEDNESDAY.plusSeconds(60);
    private final Market market = MarketFixture.btcUsdt();
    private final Account account = AccountFixture.account();

    @Test
    void 바로_체결되면_지금_가격과_테이커_수수료로_남는다() {
        Order order = openLimit("100");
        order.fillNow(price("90"));
        Position position = open(account, market, PositionSide.LONG);

        Execution execution = Execution.ofImmediate(order, position, price("90"), LATER);

        assertThat(execution.getOrder()).isSameAs(order);
        assertThat(execution.getPosition()).isSameAs(position);
        assertThat(execution.getExecutedAt()).isEqualTo(LATER);
        assertExecution(execution, "1", "90", "0.045", FeeType.TAKER, null);
    }

    @Test
    void 기다렸다가_체결되면_지정가와_메이커_수수료로_남는다() {
        Order order = openLimit("100");
        order.reserve(usdt("10.015"));
        order.fillWaiting(price("99"), LATER);

        Execution execution = Execution.ofWaiting(
                order, open(account, market, PositionSide.LONG), LATER.plusSeconds(1));

        assertThat(execution.getExecutedAt()).isEqualTo(LATER.plusSeconds(1));
        assertExecution(execution, "1", "100", "0.015", FeeType.MAKER, null);
    }

    @Test
    void 여는_체결의_수량은_포지션의_수량이_아니라_주문의_수량이다() {
        Position position = open(account, market, PositionSide.LONG);
        Order order = Order.open(account, market, PositionSide.LONG, quantity("2"), null, WEDNESDAY);
        order.fillNow(price("100"));
        position.increase(quantity("2"), price("100"), Usdt.ZERO);

        assertExecution(Execution.ofImmediate(order, position, price("100"), LATER),
                "2", "100", "0.1", FeeType.TAKER, null);
    }

    @ParameterizedTest
    @CsvSource({"LONG, 20", "SHORT, -20"})
    void 닫는_체결에는_수수료를_빼기_전_손익이_남고_포지션은_그대로다(PositionSide side, String pnl) {
        Position position = position(side, MarginMode.CROSS);
        Order order = Order.close(position, size("1"), null, WEDNESDAY);
        order.fillNow(price("120"));

        assertExecution(Execution.ofImmediate(order, position, price("120"), LATER),
                "1", "120", "0.06", FeeType.TAKER, pnl);
        assertThat(position.getQuantity()).isEqualTo(quantity("1"));
    }

    @Test
    void 기다리던_닫는_지정가_주문은_지정가로_손익을_계산한다() {
        Position position = position(PositionSide.LONG, MarginMode.CROSS);
        Order order = Order.close(position, size("0.5"), price("120"), WEDNESDAY);
        order.fillWaiting(price("130"), LATER);

        assertExecution(Execution.ofWaiting(order, position, LATER), "0.5", "120", "0.009", FeeType.MAKER, "10");
    }

    @Test
    void 닫는_지정가_주문도_바로_체결되면_지금_가격으로_남는다() {
        Position position = position(PositionSide.LONG, MarginMode.CROSS);
        Order order = Order.close(position, size("1"), price("110"), WEDNESDAY);
        order.fillNow(price("120"));

        assertExecution(Execution.ofImmediate(order, position, price("120"), LATER),
                "1", "120", "0.06", FeeType.TAKER, "20");
    }

    @ParameterizedTest
    @CsvSource({"0.2, 0.2, 0.011, 2", "0.3, 0.3, 0.0165, 3", "0.5, 0.3, 0.0165, 3"})
    void 익절은_남은_수량까지만_닫고_주문_수량은_그대로_둔다(
            String ordered, String executed, String fee, String pnl) {
        Position position = position(PositionSide.LONG, MarginMode.CROSS);
        Order order = Order.takeProfit(position, price("110"), quantity(ordered), price("100"), WEDNESDAY);
        reduce(position, "0.7");
        order.fillTriggered(price("111"));

        assertExecution(Execution.ofImmediate(order, position, price("110"), LATER),
                executed, "110", fee, FeeType.TAKER, pnl);
        assertThat(order.getQuantity()).isEqualTo(quantity(ordered));
    }

    @Test
    void 일부만_닫는_손절도_남은_수량까지만_닫는다() {
        Position position = position(PositionSide.LONG, MarginMode.CROSS);
        Order order = Order.stopLoss(position, price("90"), quantity("0.5"), price("100"), WEDNESDAY);
        reduce(position, "0.7");
        order.fillTriggered(price("90"));

        assertExecution(Execution.ofImmediate(order, position, price("90"), LATER),
                "0.3", "90", "0.0135", FeeType.TAKER, "-3");
    }

    @Test
    void 전부_닫는_손절은_그_순간의_보유_수량으로_체결된다() {
        Position position = position(PositionSide.LONG, MarginMode.CROSS);
        Order order = Order.stopLoss(position, price("90"), null, price("100"), WEDNESDAY);
        reduce(position, "0.7");
        order.fillTriggered(price("90"));

        assertExecution(Execution.ofImmediate(order, position, price("90"), LATER),
                "0.3", "90", "0.0135", FeeType.TAKER, "-3");
        assertThat(order.getQuantity()).isNull();
    }

    @Test
    void 격리_포지션을_전부_닫는_체결의_손실은_증거금까지만_남는다() {
        Position position = position(PositionSide.LONG, MarginMode.ISOLATED);
        Order liquidation = Order.liquidate(position, WEDNESDAY);
        Order stopLoss = Order.stopLoss(position, price("90"), null, price("100"), WEDNESDAY);
        stopLoss.fillTriggered(price("50"));

        for (Order order : new Order[] {liquidation, stopLoss}) {
            assertExecution(Execution.ofImmediate(order, position, price("50"), LATER),
                    "1", "50", "0.025", FeeType.TAKER, "-10");
        }
    }

    @Test
    void 익절이_아닌_닫는_주문은_보유_수량보다_많으면_체결을_만들_수_없다() {
        Position position = position(PositionSide.LONG, MarginMode.CROSS);
        Order order = Order.close(position, size("1"), price("110"), WEDNESDAY);
        reduce(position, "0.7");
        order.fillWaiting(price("110"), LATER);

        assertThatIllegalArgumentException().isThrownBy(() -> Execution.ofWaiting(order, position, LATER))
                .withMessageContaining("가진 수량보다 많이");
    }

    @Test
    void 체결되지_않은_주문으로는_만들_수_없다() {
        Position position = open(account, market, PositionSide.LONG);
        Order pending = openLimit("100");
        Order cancelled = openLimit("100");
        cancelled.cancel(CancelReason.MANUAL, LATER);

        for (Order order : new Order[] {pending, cancelled}) {
            assertThatIllegalStateException()
                    .isThrownBy(() -> Execution.ofImmediate(order, position, price("100"), LATER));
            assertThatIllegalStateException().isThrownBy(() -> Execution.ofWaiting(order, position, LATER));
        }
    }

    @Test
    void 시장가_주문은_기다렸다가_체결될_수_없다() {
        Order order = Order.open(account, market, PositionSide.LONG, quantity("1"), null, WEDNESDAY);
        order.fillNow(price("100"));

        assertThatIllegalStateException()
                .isThrownBy(() -> Execution.ofWaiting(order, open(account, market, PositionSide.LONG), LATER))
                .withMessageContaining("지정가 주문만");
    }

    @Test
    void 주문과_계좌나_시장이나_방향이_다르거나_닫힌_포지션으로는_만들_수_없다() {
        Order opening = openLimit("100");
        opening.fillNow(price("100"));
        Order closing = Order.close(open(account, market, PositionSide.LONG), size("1"), null, WEDNESDAY);
        closing.fillNow(price("100"));
        Market another = Market.register(CoinFixture.bitcoin(), MarketFixture.btcUsdtInfo());
        Position closed = open(account, market, PositionSide.LONG);
        reduce(closed, "1");

        for (Position wrong : new Position[] {
                open(AccountFixture.account(), market, PositionSide.LONG),
                open(account, another, PositionSide.LONG),
                open(account, market, PositionSide.SHORT),
                closed}) {
            assertNotPositionOfOrder(opening, wrong);
            assertNotPositionOfOrder(closing, wrong);
        }
    }

    @Test
    void 체결_일시가_없으면_만들_수_없다() {
        Order order = openLimit("100");
        order.fillNow(price("100"));
        Position position = open(account, market, PositionSide.LONG);

        assertThatNullPointerException()
                .isThrownBy(() -> Execution.ofImmediate(order, position, price("100"), null));
    }

    private Order openLimit(String limitPrice) {
        return Order.open(account, market, PositionSide.LONG, quantity("1"), price(limitPrice), WEDNESDAY);
    }

    private Position position(PositionSide side, MarginMode marginMode) {
        return PositionFixture.position(market, side, marginMode, 10, "1", "100");
    }

    private static Position open(Account account, Market market, PositionSide side) {
        return Position.open(account, market, side, quantity("1"), price("100"), Usdt.ZERO, WEDNESDAY);
    }

    private static void reduce(Position position, String quantity) {
        position.reduce(quantity(quantity), price("100"), Usdt.ZERO, CloseReason.MANUAL, LATER);
    }

    private static void assertNotPositionOfOrder(Order order, Position position) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Execution.ofImmediate(order, position, price("100"), LATER))
                .withMessage("이 주문의 포지션이 아닙니다");
    }

    private static void assertExecution(
            Execution execution, String quantity, String price, String fee, FeeType feeType, @Nullable String pnl) {
        assertThat(execution.getQuantity()).isEqualTo(quantity(quantity));
        assertThat(execution.getPrice()).isEqualTo(price(price));
        assertThat(execution.getFee()).isEqualTo(usdt(fee));
        assertThat(execution.getFeeType()).isEqualTo(feeType);
        assertThat(execution.getPnl()).isEqualTo(pnl == null ? null : usdt(pnl));
    }
}
