package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.order.OrderFixture.size;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.position.CloseReason;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionFixture;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.Usdt;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class OrderCancellationPolicyTest {
    private final OrderCancellationPolicy policy = new OrderCancellationPolicy();
    private final Market market = MarketFixture.btcUsdt();
    private final Account account = AccountFixture.account();
    private final Position position = position();

    @Test
    void 닫는_수량의_합계가_보유_수량을_넘으면_오래된_주문부터_취소한다() {
        Order first = close("0.2", 1);
        Order second = close("0.1", 2);
        Order added = close("0.8", 3);

        assertThat(policy.findExcessCloseOrders(List.of(added, second, first), position.getQuantity()))
                .containsExactly(first);
    }

    @Test
    void 합계가_보유_수량과_같으면_취소하지_않는다() {
        assertThat(policy.findExcessCloseOrders(List.of(close("0.2", 1), close("0.8", 2)), position.getQuantity()))
                .isEmpty();
    }

    @Test
    void 보유_수량이_줄어도_넘지_않을_때까지_취소한다() {
        Order first = close("0.2", 1);
        Order second = close("0.3", 2);
        Order third = close("0.4", 3);
        reduce("0.6");

        assertThat(policy.findExcessCloseOrders(List.of(first, second, third), position.getQuantity()))
                .containsExactly(first, second);
    }

    @Test
    void 익절과_취소된_주문과_여는_주문은_합계에_넣지_않는다() {
        Order cancelled = close("1", 1);
        cancelled.cancel(CancelReason.MANUAL, WEDNESDAY);
        Order kept = close("1", 5);

        assertThat(policy.findExcessCloseOrders(
                List.of(cancelled, takeProfit(), open(2), kept), position.getQuantity())).isEmpty();
    }

    @Test
    void 포지션이_닫히면_익절까지_남은_닫는_주문을_모두_취소한다() {
        Order takeProfit = takeProfit();
        Order close = close("0.1", 5);
        Order opening = open(1);
        Order stopLoss = Order.stopLoss(position, price("90"), null, price("100"), WEDNESDAY.plusSeconds(6));
        reduce("1");

        assertThat(policy.findExcessCloseOrders(List.of(stopLoss, close, opening, takeProfit), position.getQuantity()))
                .containsExactly(takeProfit, close, stopLoss);
    }

    @Test
    void 주문한_시각이_같으면_먼저_저장한_주문부터_취소한다() {
        Order later = close("0.6", 1);
        Order earlier = close("0.6", 1);
        ReflectionTestUtils.setField(later, "id", 2L);
        ReflectionTestUtils.setField(earlier, "id", 1L);

        assertThat(policy.findExcessCloseOrders(List.of(later, earlier), position.getQuantity()))
                .containsExactly(earlier);

        Order unsaved = close("0.6", 1);
        assertThat(policy.findExcessCloseOrders(List.of(unsaved, earlier), position.getQuantity()))
                .containsExactly(earlier);
    }

    @Test
    void 일부만_닫히면_남은_수량보다_큰_익절도_그대로_둔다() {
        Order takeProfit = takeProfit();
        reduce("0.7");

        assertThat(policy.findExcessCloseOrders(List.of(takeProfit), position.getQuantity())).isEmpty();
    }

    /** 주문마다 10.015씩 묶는다. */
    @Test
    void 묶은_돈이_모자라면_모자라지_않을_때까지_오래된_여는_주문부터_취소한다() {
        Order first = open(1);
        Order second = open(2);
        Order third = open(3);
        List<Order> orders = List.of(third, close("0.1", 0), first, second);

        assertThat(policy.findUnaffordableOpenOrders(orders, Usdt.ZERO)).isEmpty();
        assertThat(policy.findUnaffordableOpenOrders(orders, usdt("-10.015"))).containsExactly(first);
        assertThat(policy.findUnaffordableOpenOrders(orders, usdt("-10.01500001"))).containsExactly(first, second);
        assertThat(policy.findUnaffordableOpenOrders(orders, usdt("-1000"))).containsExactly(first, second, third);
    }

    private Order close(String quantity, int seconds) {
        return Order.close(position, size(quantity), price("100"), WEDNESDAY.plusSeconds(seconds));
    }

    private Order takeProfit() {
        return Order.takeProfit(position, price("110"), quantity("1"), price("100"), WEDNESDAY);
    }

    private Order open(int seconds) {
        Order order = Order.open(
                account, market, PositionSide.LONG, quantity("1"), price("100"), WEDNESDAY.plusSeconds(seconds));
        order.reserve(usdt("10.015"));
        return order;
    }

    private Position position() {
        return PositionFixture.position(market, PositionSide.LONG, MarginMode.CROSS, 10, "1", "100");
    }

    private void reduce(String quantity) {
        position.reduce(quantity(quantity), price("100"), Usdt.ZERO, CloseReason.MANUAL, WEDNESDAY);
    }
}
