package coin.coinzzickmock.domain.market;

import java.math.BigDecimal;
import java.util.Objects;
import org.springframework.util.Assert;

public record MarketRegisterInfo(
        BigDecimal priceStep,
        BigDecimal quantityStep,
        BigDecimal minQuantity,
        int maxLeverage,
        FundingSchedule fundingSchedule
) {
    private static final int MAX_STEP_SCALE = 8;

    public MarketRegisterInfo {
        Objects.requireNonNull(fundingSchedule);
        Assert.isTrue(priceStep.signum() > 0, "가격 단위는 0보다 커야 합니다");
        Assert.isTrue(quantityStep.signum() > 0, "수량 단위는 0보다 커야 합니다");
        Assert.isTrue(fitsScale(priceStep) && fitsScale(quantityStep), "가격 단위와 수량 단위는 소수 8자리까지 쓸 수 있습니다");
        Assert.isTrue(minQuantity.signum() > 0 && minQuantity.remainder(quantityStep).signum() == 0,
                "최소 주문 수량은 0보다 크고 수량 단위에 맞아야 합니다");
        Assert.isTrue(maxLeverage >= 1, "최대 레버리지는 1배 이상이어야 합니다");
    }

    /** 저장할 수 있는 자릿수를 넘으면 단위가 반올림되어 0이 될 수 있다. */
    private static boolean fitsScale(BigDecimal step) {
        return step.stripTrailingZeros().scale() <= MAX_STEP_SCALE;
    }
}
