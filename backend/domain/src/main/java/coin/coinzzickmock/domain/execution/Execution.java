package coin.coinzzickmock.domain.execution;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.order.FeeType;
import coin.coinzzickmock.domain.order.Order;
import coin.coinzzickmock.domain.order.OrderStatus;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 한 번 쓰고 고치지 않는다. 열 때는 포지션을 연 뒤에, 닫을 때는 포지션을 줄이기 전에 만든다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Execution extends AbstractEntity {
    @OneToOne
    private Order order;

    @ManyToOne
    private Position position;

    private CoinQuantity quantity;
    private CoinPrice price;
    private Usdt fee;
    private FeeType feeType;

    /** 닫는 체결에만 있다. 수수료를 빼기 전 금액이다. */
    private @Nullable Usdt pnl;

    private Instant executedAt;

    public static Execution ofImmediate(Order order, Position position, CoinPrice price, Instant now) {
        return of(order, position, price, FeeType.TAKER, now);
    }

    public static Execution ofWaiting(Order order, Position position, Instant now) {
        Assert.state(order.getLimitPrice() != null, "지정가 주문만 기다렸다가 체결됩니다");

        return of(order, position, order.getLimitPrice(), FeeType.MAKER, now);
    }

    private static Execution of(Order order, Position position, CoinPrice price, FeeType feeType, Instant now) {
        Assert.state(order.getStatus() == OrderStatus.FILLED, "체결된 주문이 아닙니다");
        Assert.isTrue(isPositionOf(order, position), "이 주문의 포지션이 아닙니다");

        CoinQuantity quantity = quantityOf(order, position);

        Execution execution = new Execution();
        execution.order = order;
        execution.position = position;
        execution.quantity = quantity;
        execution.price = price;
        execution.fee = feeType.feeOf(price, quantity);
        execution.feeType = feeType;
        execution.pnl = order.isOpening() ? null : position.closingPnl(quantity, price);
        execution.executedAt = Objects.requireNonNull(now);

        return execution;
    }

    private static boolean isPositionOf(Order order, Position position) {
        return position.isOpen()
                && position.getAccount().equals(order.getAccount())
                && position.getMarket().equals(order.getMarket())
                && position.getSide() == order.getSide();
    }

    /** 익절/손절은 걸어 둔 사이에 포지션이 줄었으면 남은 만큼만 닫는다. */
    private static CoinQuantity quantityOf(Order order, Position position) {
        CoinQuantity ordered = order.getQuantity();
        CoinQuantity held = position.getQuantity();

        if (order.getTrigger() == null) {
            return ordered;
        }

        return ordered == null || ordered.compareTo(held) > 0 ? held : ordered;
    }
}
