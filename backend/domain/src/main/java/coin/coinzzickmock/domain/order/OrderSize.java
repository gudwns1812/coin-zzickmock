package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.account.InsufficientBalanceException;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

public record OrderSize(@Nullable CoinQuantity quantity, @Nullable Integer percent) {
    private static final int FULL = 100;

    public OrderSize {
        Assert.isTrue((quantity == null) != (percent == null), "수량과 퍼센트 중 하나만 정해야 합니다");
        Assert.isTrue(percent == null || (percent >= 1 && percent <= FULL), "퍼센트는 1부터 100까지 쓸 수 있습니다");
    }

    public static OrderSize ofQuantity(CoinQuantity quantity) {
        return new OrderSize(quantity, null);
    }

    public static OrderSize ofPercent(int percent) {
        return new OrderSize(null, percent);
    }

    public CoinQuantity toOpenQuantity(Usdt availableBalance, OpenCost cost, CoinQuantity step) {
        if (quantity != null) {
            return quantity;
        }
        if (!availableBalance.isPositive()) {
            throw new InsufficientBalanceException();
        }

        return cost.affordableQuantity(availableBalance.multiply(ratio()), step);
    }

    CoinQuantity toCloseQuantity(CoinQuantity held, CoinQuantity step) {
        if (quantity != null) {
            return quantity;
        }

        return CoinQuantity.roundDown(held.value().multiply(ratio()), step);
    }

    private BigDecimal ratio() {
        return BigDecimal.valueOf(percent, 2);
    }
}
