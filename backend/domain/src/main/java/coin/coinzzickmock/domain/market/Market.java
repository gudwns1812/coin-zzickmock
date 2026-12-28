package coin.coinzzickmock.domain.market;

import coin.coinzzickmock.domain.coin.Coin;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToOne;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.NaturalId;
import org.springframework.util.Assert;

/** 코인을 USDT로 거래하는 곳. 코인마다 하나씩 있다. 주문 단위와 레버리지 한도는 시장마다 다르다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Market extends AbstractEntity {
    private static final String QUOTE_CURRENCY = "USDT";

    @OneToOne
    private Coin coin;

    @NaturalId
    private String symbol;

    private CoinPrice priceStep;
    private CoinQuantity quantityStep;
    private CoinQuantity minQuantity;
    private int maxLeverage;

    private FundingSchedule fundingSchedule;
    private MarketStatus status;

    public static Market register(Coin coin, MarketRegisterInfo info) {
        Market market = new Market();
        market.coin = coin;
        market.symbol = coin.getSymbol() + QUOTE_CURRENCY;
        market.priceStep = info.priceStep();
        market.quantityStep = info.quantityStep();
        market.minQuantity = info.minQuantity();
        market.maxLeverage = info.maxLeverage();
        market.fundingSchedule = info.fundingSchedule();
        market.status = MarketStatus.ACTIVE;

        return market;
    }

    public void validatePrice(CoinPrice price) {
        Assert.isTrue(isMultipleOf(price.value().amount(), priceStep.value().amount()), "가격이 시장의 가격 단위에 맞지 않습니다");
    }

    public void validateQuantity(CoinQuantity quantity) {
        Assert.isTrue(quantity.compareTo(minQuantity) >= 0, "수량이 최소 주문 수량보다 적습니다");
        Assert.isTrue(isMultipleOfQuantityStep(quantity), "수량이 시장의 수량 단위에 맞지 않습니다");
    }

    public boolean isMultipleOfQuantityStep(CoinQuantity quantity) {
        return isMultipleOf(quantity.value(), quantityStep.value());
    }

    /** 계산해서 나온 수량을 단위에 맞게 자르기만 한다. 결과가 최소 주문 수량보다 적을 수 있다. */
    public CoinQuantity roundDownQuantity(BigDecimal quantity) {
        Assert.isTrue(quantity.signum() >= 0, "수량은 0 이상이어야 합니다");

        BigDecimal step = quantityStep.value();
        return new CoinQuantity(quantity.divide(step, 0, RoundingMode.DOWN).multiply(step));
    }

    public void validateLeverage(int leverage) {
        Assert.isTrue(leverage >= 1 && leverage <= maxLeverage, "레버리지는 1배부터 시장의 최대 레버리지까지 쓸 수 있습니다");
    }

    public void suspend() {
        Assert.state(isActive(), "이미 거래가 중지된 시장입니다");

        this.status = MarketStatus.SUSPENDED;
    }

    public void resume() {
        Assert.state(!isActive(), "이미 거래 중인 시장입니다");

        this.status = MarketStatus.ACTIVE;
    }

    /** 거래가 중지된 시장에서는 여는 주문을 할 수 없다. 닫는 주문은 할 수 있다. */
    public boolean isActive() {
        return status == MarketStatus.ACTIVE;
    }

    public Instant nextFundingAt(Instant now) {
        return fundingSchedule.nextFundingAt(now);
    }

    private static boolean isMultipleOf(BigDecimal value, BigDecimal step) {
        return value.remainder(step).signum() == 0;
    }
}
