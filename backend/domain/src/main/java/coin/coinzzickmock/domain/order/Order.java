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

    @ManyToOne
    private @Nullable Position position;

    private PositionSide side;
    private OrderPurpose purpose;
    private OrderType type;
    private OrderStatus status;

    /** 전부 닫는 익절/손절은 발동할 때 정해진다. */
    private @Nullable CoinQuantity quantity;

    private @Nullable CoinPrice limitPrice;
    private @Nullable Instant limitPriceSetAt;
    private @Nullable Usdt reservedAmount;

    private @Nullable Trigger trigger;
    private @Nullable Execution execution;
    private Instant orderedAt;

    public static Order openMarket(
            Account account, Market market, PositionSide side, OrderSize size, CoinPrice lastPrice, Instant now) {
        Order order = open(account, market, side, OrderType.MARKET, now);
        order.decideOpenQuantity(size, order.openCost(lastPrice, FeeType.TAKER));

        return order;
    }

    public static Order openLimit(
            Account account,
            Market market,
            PositionSide side,
            OrderSize size,
            CoinPrice limitPrice,
            CoinPrice lastPrice,
            Instant now) {
        Order order = open(account, market, side, OrderType.LIMIT, now);
        order.applyLimitPrice(limitPrice, now);

        OpenCost cost = order.isExecutableAt(lastPrice)
                ? order.openCost(lastPrice, FeeType.TAKER)
                : order.openCost(limitPrice, FeeType.MAKER);
        order.decideOpenQuantity(size, cost);

        return order;
    }

    public static Order closeMarket(Position position, OrderSize size, Instant now) {
        return close(position, OrderType.MARKET, size, now);
    }

    public static Order closeLimit(Position position, OrderSize size, CoinPrice limitPrice, Instant now) {
        Order order = close(position, OrderType.LIMIT, size, now);
        order.applyLimitPrice(limitPrice, now);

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

    public static Order liquidate(Position position, Instant now) {
        CoinQuantity quantity = position.getQuantity();
        position.requireClosable(quantity);

        return createFor(position, OrderPurpose.LIQUIDATION, OrderType.MARKET, quantity, now);
    }

    private static Order open(Account account, Market market, PositionSide side, OrderType type, Instant now) {
        Assert.state(market.isActive(), "거래가 중지된 시장에서는 포지션을 열 수 없습니다");

        return create(account, market, side, OrderPurpose.OPEN, type, null, now);
    }

    private static Order close(Position position, OrderType type, OrderSize size, Instant now) {
        CoinQuantity step = position.getMarket().getQuantityStep();
        CoinQuantity quantity = size.toCloseQuantity(position.getQuantity(), step);
        position.requireClosable(quantity);

        return createFor(position, OrderPurpose.CLOSE, type, quantity, now);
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

        Trigger trigger = new Trigger(type, price, quantity == null);
        Assert.isTrue(!trigger.isReached(position.getSide(), markPrice), "이미 도달한 가격으로는 익절/손절을 걸 수 없습니다");

        Order order = createFor(position, OrderPurpose.CLOSE, OrderType.MARKET, quantity, now);
        order.trigger = trigger;

        return order;
    }

    private static Order createFor(
            Position position, OrderPurpose purpose, OrderType type, @Nullable CoinQuantity quantity, Instant now) {
        Order order = create(
                position.getAccount(), position.getMarket(), position.getSide(), purpose, type, quantity, now);
        order.position = position;

        return order;
    }

    private static Order create(
            Account account,
            Market market,
            PositionSide side,
            OrderPurpose purpose,
            OrderType type,
            @Nullable CoinQuantity quantity,
            Instant now) {
        Order order = new Order();
        order.account = Objects.requireNonNull(account);
        order.market = market;
        order.side = Objects.requireNonNull(side);
        order.purpose = purpose;
        order.type = type;
        order.status = OrderStatus.PENDING;
        order.quantity = quantity;
        order.orderedAt = Objects.requireNonNull(now);

        return order;
    }

    public boolean isExecutableAt(CoinPrice price) {
        if (trigger != null) {
            return false;
        }
        if (limitPrice == null) {
            return true;
        }

        int compared = price.value().compareTo(limitPrice.value());

        return isBuy() ? compared <= 0 : compared >= 0;
    }

    public boolean isTriggeredAt(CoinPrice markPrice) {
        return trigger != null && trigger.isReached(side, markPrice);
    }

    public Usdt reserve() {
        requirePending();
        Assert.state(isOpening() && limitPrice != null, "여는 지정가 주문만 돈을 묶습니다");
        Assert.state(reservedAmount == null, "이미 돈을 묶은 주문입니다");

        Usdt amount = openCost(limitPrice, FeeType.MAKER).of(quantity);

        this.reservedAmount = amount;

        return amount;
    }

    public void fillNow(CoinPrice price, Instant now) {
        requirePending();
        Assert.state(reservedAmount == null, "돈을 묶고 기다리는 주문은 fillWaiting으로 체결합니다");
        Assert.state(isExecutableAt(price), "이 가격에는 체결할 수 없습니다");

        fill(price, FeeType.TAKER, now);
    }

    public Optional<Usdt> fillWaiting(CoinPrice tradePrice, Instant tradedAt, Instant now) {
        requirePending();
        Assert.state(limitPrice != null, "지정가 주문이 아닙니다");
        Assert.state(!isOpening() || reservedAmount != null, "돈을 묶지 않은 여는 주문입니다");
        Assert.state(tradedAt.isAfter(limitPriceSetAt), "지정가를 정하기 전에 일어난 체결입니다");
        Assert.state(isExecutableAt(tradePrice), "이 가격에는 체결할 수 없습니다");

        fill(limitPrice, FeeType.MAKER, now);

        return release();
    }

    public void fillTriggered(CoinPrice markPrice, CoinPrice price, Instant now) {
        requirePending();
        Assert.state(isTriggeredAt(markPrice), "아직 발동하지 않은 주문입니다");
        Assert.state(position.isOpen(), "이미 닫힌 포지션입니다");

        CoinQuantity held = position.getQuantity();
        if (quantity == null || quantity.compareTo(held) > 0) {
            this.quantity = held;
        }

        fill(price, FeeType.TAKER, now);
    }

    public void linkPosition(Position position) {
        Assert.state(isOpening() && status == OrderStatus.FILLED, "체결된 여는 주문에만 포지션을 연결할 수 있습니다");
        Assert.state(this.position == null, "이미 포지션이 연결된 주문입니다");
        Assert.isTrue(position.getAccount().equals(account) && position.getMarket().equals(market)
                && position.getSide() == side, "이 주문으로 연 포지션이 아닙니다");

        this.position = position;
    }

    /** 그다음은 새로 넣은 주문처럼 fillNow나 reserve를 부른다. */
    public Optional<Usdt> changeLimitPrice(CoinPrice price, Instant now) {
        requirePending();
        Assert.state(type == OrderType.LIMIT, "지정가 주문만 가격을 바꿀 수 있습니다");

        applyLimitPrice(price, now);

        return release();
    }

    public Optional<Usdt> cancel() {
        requirePending();
        Assert.state(purpose != OrderPurpose.LIQUIDATION, "청산 주문은 취소할 수 없습니다");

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

        return type == OrderType.LIMIT ? CloseReason.LIMIT_CLOSE : CloseReason.MANUAL;
    }

    public boolean isPending() {
        return status == OrderStatus.PENDING;
    }

    public boolean isOpening() {
        return purpose == OrderPurpose.OPEN;
    }

    private void fill(CoinPrice price, FeeType feeType, Instant now) {
        this.execution = Execution.of(price, quantity, feeType, now);
        this.status = OrderStatus.FILLED;
    }

    private Optional<Usdt> release() {
        Optional<Usdt> released = Optional.ofNullable(reservedAmount);
        this.reservedAmount = null;

        return released;
    }

    private OpenCost openCost(CoinPrice price, FeeType feeType) {
        return new OpenCost(price, account.tradingSettingOf(market).getLeverage(), feeType);
    }

    private void decideOpenQuantity(OrderSize size, OpenCost cost) {
        CoinQuantity decided = size.toOpenQuantity(account.availableBalance(), cost, market.getQuantityStep());
        market.validateQuantity(decided);

        this.quantity = decided;
    }

    private void applyLimitPrice(CoinPrice price, Instant now) {
        market.validatePrice(price);

        this.limitPrice = price;
        this.limitPriceSetAt = Objects.requireNonNull(now);
    }

    private boolean isBuy() {
        return isOpening() == (side == PositionSide.LONG);
    }

    private void requirePending() {
        Assert.state(isPending(), "대기 중인 주문이 아닙니다");
    }
}
