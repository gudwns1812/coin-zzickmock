package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.shared.Usdt;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

public class OrderCancellationPolicy {
    private static final Comparator<Order> OLDEST_FIRST = Comparator.comparing(Order::getOrderedAt)
            .thenComparing(Order::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    /** 새 주문은 가장 최근 것이고 혼자서는 보유 수량을 넘지 않으므로 고르지 않는다. */
    public List<Order> findExcessCloseOrders(Collection<Order> positionOrders, CoinQuantity held) {
        List<Order> closing = positionOrders.stream()
                .filter(Order::isPending)
                .filter(order -> !order.isOpening())
                .sorted(OLDEST_FIRST)
                .toList();

        if (held.isZero()) {
            return closing;
        }

        List<Order> counted = closing.stream().filter(order -> order.getTrigger() == null).toList();
        CoinQuantity total = counted.stream().map(Order::getQuantity).reduce(CoinQuantity.ZERO, CoinQuantity::plus);
        List<Order> excess = new ArrayList<>();

        for (Order order : counted) {
            if (total.compareTo(held) <= 0) {
                break;
            }

            excess.add(order);
            total = total.minus(order.getQuantity());
        }

        return excess;
    }

    public List<Order> findUnaffordableOpenOrders(Collection<Order> orders, Usdt availableBalance) {
        List<Order> reserved = orders.stream()
                .filter(order -> order.getReservedAmount() != null)
                .sorted(OLDEST_FIRST)
                .toList();
        Usdt available = availableBalance;
        List<Order> unaffordable = new ArrayList<>();

        for (Order order : reserved) {
            if (!available.isNegative()) {
                break;
            }

            unaffordable.add(order);
            available = available.plus(order.getReservedAmount());
        }

        return unaffordable;
    }
}
