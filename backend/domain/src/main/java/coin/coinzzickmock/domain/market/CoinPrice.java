package coin.coinzzickmock.domain.market;

import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Embeddable;
import org.springframework.util.Assert;

/** 코인 1개가 몇 USDT인지. 0보다 크다. */
@Embeddable
public record CoinPrice(Usdt value) {
    public CoinPrice {
        Assert.isTrue(value.isPositive(), "가격은 0보다 커야 합니다");
    }

    /** 금액의 합계를 수량으로 나눈 평균 가격 */
    public static CoinPrice average(Usdt totalValue, CoinQuantity quantity) {
        return new CoinPrice(totalValue.divide(quantity.value()));
    }

    public static CoinPrice averageDown(Usdt totalValue, CoinQuantity quantity) {
        return new CoinPrice(totalValue.divideDown(quantity.value()));
    }

    /** 가격 x 수량 */
    public Usdt multiply(CoinQuantity quantity) {
        return value.multiply(quantity.value());
    }
}
