package coin.coinzzickmock.domain.market;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.util.Assert;

/** 코인의 수량. 음수일 수 없고, 소수 8자리에서 반올림한다. */
@Embeddable
public record CoinQuantity(BigDecimal value) implements Comparable<CoinQuantity> {
    private static final int SCALE = 8;
    public static final CoinQuantity ZERO = new CoinQuantity(BigDecimal.ZERO);

    public CoinQuantity {
        Assert.isTrue(value.signum() >= 0, "수량은 음수일 수 없습니다");
        value = value.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** 계산해서 나온 수량을 단위에 맞게 자른다. 결과가 최소 주문 수량보다 적을 수 있다. */
    public static CoinQuantity roundDown(BigDecimal value, CoinQuantity step) {
        Assert.isTrue(value.signum() >= 0, "수량은 0 이상이어야 합니다");

        return new CoinQuantity(value.divide(step.value, 0, RoundingMode.DOWN).multiply(step.value));
    }

    public CoinQuantity plus(CoinQuantity other) {
        return new CoinQuantity(value.add(other.value));
    }

    public CoinQuantity minus(CoinQuantity other) {
        return new CoinQuantity(value.subtract(other.value));
    }

    public boolean isZero() {
        return value.signum() == 0;
    }

    @Override
    public int compareTo(CoinQuantity other) {
        return value.compareTo(other.value);
    }
}
