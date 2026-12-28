package coin.coinzzickmock.domain.market;

import java.util.Objects;
import org.springframework.util.Assert;

public record MarketRegisterInfo(
        CoinPrice priceStep,
        CoinQuantity quantityStep,
        CoinQuantity minQuantity,
        int maxLeverage,
        FundingSchedule fundingSchedule
) {
    public MarketRegisterInfo {
        Objects.requireNonNull(priceStep);
        Objects.requireNonNull(fundingSchedule);

        Assert.isTrue(!quantityStep.isZero(), "수량 단위는 0보다 커야 합니다");
        Assert.isTrue(!minQuantity.isZero() && minQuantity.value().remainder(quantityStep.value()).signum() == 0,
                "최소 주문 수량은 0보다 크고 수량 단위에 맞아야 합니다");
        Assert.isTrue(maxLeverage >= 1, "최대 레버리지는 1배 이상이어야 합니다");
    }
}
