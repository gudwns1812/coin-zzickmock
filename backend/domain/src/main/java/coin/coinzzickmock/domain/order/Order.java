package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.position.CloseReason;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 계좌를 바꾸지 않고 풀 돈을 돌려준다. 부르는 쪽은 같은 트랜잭션에서 계좌에 반영해야 한다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends AbstractEntity {
    @ManyToOne
    private Account account;

    @ManyToOne
    private Market market;

    private PositionSide side;
    private OrderPurpose purpose;
    private OrderStatus status;

    /** 전부 닫는 익절/손절에는 없다. 실제로 닫은 수량은 체결에 남는다. */
    private @Nullable CoinQuantity quantity;

    private @Nullable CoinPrice limitPrice;
    private @Nullable Instant limitPriceSetAt;
    private @Nullable Usdt reservedAmount;

    private @Nullable Trigger trigger;
    private @Nullable Cancellation cancellation;

    private Instant orderedAt;

    /** 지정가가 없으면 시장가 주문이다. */
    public static Order open(
            Account account,
            Market market,
            PositionSide side,
            CoinQuantity quantity,
            @Nullable CoinPrice limitPrice,
            Instant now) {
        Assert.state(market.isActive(), "거래가 중지된 시장에서는 포지션을 열 수 없습니다");
        market.validateQuantity(quantity);

        Order order = create(account, market, side, OrderPurpose.OPEN, quantity, now);
        if (limitPrice != null) {
            order.applyLimitPrice(limitPrice, now);
        }

        return order;
    }

    /** 지정가가 없으면 시장가 주문이다. */
    public static Order close(Position position, OrderSize size, @Nullable CoinPrice limitPrice, Instant now) {
        CoinQuantity step = position.getMarket().getQuantityStep();
        CoinQuantity quantity = size.toCloseQuantity(position.getQuantity(), step);
        position.requireClosable(quantity);

        Order order = create(
                position.getAccount(), position.getMarket(), position.getSide(),
                OrderPurpose.CLOSE, quantity, now);
        if (limitPrice != null) {
            order.applyLimitPrice(limitPrice, now);
        }

        return order;
    }

    public static Order takeProfit(
            Position position, CoinPrice price, @Nullable CoinQuantity quantity, CoinPrice markPrice, Instant now) {
        return closeOnTrigger(position, TriggerType.TAKE_PROFIT, price, quantity, markPrice, now);
    }

    public static Order stopLoss(
            Position position, CoinPrice price, @Nullable CoinQuantity quantity, CoinPrice markPrice, Instant now) {
        return closeOnTrigger(position, TriggerType.STOP_LOSS, price, quantity, markPrice, now);
    }

    /** 기다리지 않으므로 만들 때부터 체결된 상태다. */
    public static Order liquidate(Position position, Instant now) {
        CoinQuantity quantity = position.getQuantity();
        position.requireClosable(quantity);

        Order order = create(
                position.getAccount(), position.getMarket(), position.getSide(),
                OrderPurpose.LIQUIDATION, quantity, now);
        order.status = OrderStatus.FILLED;

        return order;
    }

    private static Order closeOnTrigger(
            Position position,
            TriggerType type,
            CoinPrice price,
            @Nullable CoinQuantity quantity,
            CoinPrice markPrice,
            Instant now) {
        position.requireClosable(quantity == null ? position.getQuantity() : quantity);
        position.getMarket().validatePrice(price);

        Trigger trigger = new Trigger(type, price);
        Assert.isTrue(!trigger.isReached(position.getSide(), markPrice), "이미 도달한 가격으로는 익절/손절을 걸 수 없습니다");

        Order order = create(
                position.getAccount(), position.getMarket(), position.getSide(),
                OrderPurpose.CLOSE, quantity, now);
        order.trigger = trigger;

        return order;
    }

    private static Order create(
            Account account,
            Market market,
            PositionSide side,
            OrderPurpose purpose,
            @Nullable CoinQuantity quantity,
            Instant now) {
        Order order = new Order();
        order.account = Objects.requireNonNull(account);
        order.market = market;
        order.side = Objects.requireNonNull(side);
        order.purpose = purpose;
        order.status = OrderStatus.PENDING;
        order.quantity = quantity;
        order.orderedAt = Objects.requireNonNull(now);

        return order;
    }

    public boolean isExecutableAt(CoinPrice price) {
        if (trigger != null) {
            return false;
        }

        return limitPrice == null || purpose.isExecutable(side, limitPrice, price);
    }

    public boolean isTriggeredAt(CoinPrice markPrice) {
        return trigger != null && trigger.isReached(side, markPrice);
    }

    public void reserve(Usdt amount) {
        requirePending();
        Assert.state(isOpening() && limitPrice != null, "여는 지정가 주문만 돈을 묶습니다");
        Assert.state(reservedAmount == null, "이미 돈을 묶은 주문입니다");
        Assert.isTrue(amount.isPositive(), "묶을 돈은 0보다 커야 합니다");

        this.reservedAmount = amount;
    }

    public void fillNow(CoinPrice lastPrice) {
        requirePending();
        Assert.state(reservedAmount == null, "돈을 묶고 기다리는 주문은 fillWaiting으로 체결합니다");
        Assert.state(isExecutableAt(lastPrice), "이 가격에는 체결할 수 없습니다");

        this.status = OrderStatus.FILLED;
    }

    public Optional<Usdt> fillWaiting(CoinPrice tradePrice, Instant tradedAt) {
        requirePending();
        Assert.state(limitPrice != null, "지정가 주문이 아닙니다");
        Assert.state(!isOpening() || reservedAmount != null, "돈을 묶지 않은 여는 주문입니다");
        Assert.state(tradedAt.isAfter(limitPriceSetAt), "지정가를 정하기 전에 일어난 체결입니다");
        Assert.state(isExecutableAt(tradePrice), "이 가격에는 체결할 수 없습니다");

        this.status = OrderStatus.FILLED;

        return release();
    }

    public void fillTriggered(CoinPrice markPrice) {
        requirePending();
        Assert.state(isTriggeredAt(markPrice), "아직 발동하지 않은 주문입니다");

        this.status = OrderStatus.FILLED;
    }

    /** 그다음은 새로 넣은 주문처럼 fillNow나 reserve를 부른다. */
    public Optional<Usdt> changeLimitPrice(CoinPrice price, Instant now) {
        requirePending();
        Assert.state(limitPrice != null, "지정가 주문만 가격을 바꿀 수 있습니다");

        applyLimitPrice(price, now);

        return release();
    }

    public Optional<Usdt> cancel(CancelReason reason, Instant now) {
        requirePending();

        this.cancellation = new Cancellation(reason, now);
        this.status = OrderStatus.CANCELLED;

        return release();
    }

    public CloseReason closeReason() {
        Assert.state(!isOpening(), "여는 주문에는 닫은 이유가 없습니다");

        if (purpose == OrderPurpose.LIQUIDATION) {
            return CloseReason.LIQUIDATION;
        }
        if (trigger != null) {
            return trigger.type() == TriggerType.TAKE_PROFIT ? CloseReason.TAKE_PROFIT : CloseReason.STOP_LOSS;
        }

        return limitPrice != null ? CloseReason.LIMIT_CLOSE : CloseReason.MANUAL;
    }

    public boolean isPending() {
        return status == OrderStatus.PENDING;
    }

    public boolean isOpening() {
        return purpose == OrderPurpose.OPEN;
    }

    private Optional<Usdt> release() {
        Optional<Usdt> released = Optional.ofNullable(reservedAmount);
        this.reservedAmount = null;

        return released;
    }

    private void applyLimitPrice(CoinPrice price, Instant now) {
        market.validatePrice(price);

        this.limitPrice = price;
        this.limitPriceSetAt = Objects.requireNonNull(now);
    }

    private void requirePending() {
        Assert.state(isPending(), "대기 중인 주문이 아닙니다");
    }
}
