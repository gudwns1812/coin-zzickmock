package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.position.Position;
import coin.coinzzickmock.domain.position.PositionSide;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 포지션을 열 때 드는 증거금과 수수료 */
public record OpenCost(CoinPrice price, int leverage, FeeType feeType) {
    public OpenCost {
        Objects.requireNonNull(price);
        Objects.requireNonNull(feeType);
        Assert.isTrue(leverage >= 1, "레버리지는 1배 이상이어야 합니다");
    }

    /** 바로 체결되면 최근 체결가와 테이커, 기다리면 지정가와 메이커로 계산한다. */
    public static OpenCost of(
            PositionSide side,
            @Nullable CoinPrice limitPrice,
            CoinPrice lastPrice,
            int leverage) {
        if (limitPrice == null || OrderPurpose.OPEN.isExecutable(side, limitPrice, lastPrice)) {
            return new OpenCost(lastPrice, leverage, FeeType.TAKER);
        }

        return new OpenCost(limitPrice, leverage, FeeType.MAKER);
    }

    public Usdt of(CoinQuantity quantity) {
        return Position.requiredMargin(price, quantity, leverage).plus(feeType.feeOf(price, quantity));
    }

    CoinQuantity affordableQuantity(Usdt budget, CoinQuantity step) {
        CoinQuantity quantity = CoinQuantity.roundDown(divide(budget), step);

        // 증거금은 올림하고 수수료는 반올림하므로 아주 조금 넘을 수 있다.
        while (of(quantity).compareTo(budget) > 0) {
            quantity = quantity.minus(step);
        }

        return quantity;
    }

    /** 수량 = 쓸 돈 x 레버리지 / (가격 x (1 + 레버리지 x 수수료율)) */
    private BigDecimal divide(Usdt budget) {
        BigDecimal times = BigDecimal.valueOf(leverage);
        BigDecimal divisor = price.value().amount().multiply(BigDecimal.ONE.add(times.multiply(feeType.rate())));

        return budget.amount().multiply(times).divide(divisor, budget.amount().scale(), RoundingMode.DOWN);
    }
}
