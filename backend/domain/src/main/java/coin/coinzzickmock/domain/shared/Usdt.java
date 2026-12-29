package coin.coinzzickmock.domain.shared;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.util.Assert;

/** USDT 금액. 소수 8자리에서 반올림한다. 손실이나 줄어든 돈을 나타낼 때는 음수일 수 있다. */
@Embeddable
public record Usdt(BigDecimal amount) implements Comparable<Usdt> {
    private static final int SCALE = 8;
    public static final Usdt ZERO = new Usdt(BigDecimal.ZERO);

    public Usdt {
        amount = amount.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public Usdt divide(BigDecimal divisor) {
        return new Usdt(amount.divide(divisor, SCALE, RoundingMode.HALF_UP));
    }

    public Usdt divideDown(BigDecimal divisor) {
        return new Usdt(amount.divide(divisor, SCALE, RoundingMode.FLOOR));
    }

    /** 나누어떨어지지 않으면 올림한다. */
    public Usdt divideUp(int divisor) {
        return new Usdt(amount.divide(BigDecimal.valueOf(divisor), SCALE, RoundingMode.CEILING));
    }

    public Usdt plus(Usdt other) {
        return new Usdt(amount.add(other.amount));
    }

    public Usdt minus(Usdt other) {
        return new Usdt(amount.subtract(other.amount));
    }

    public Usdt multiply(BigDecimal rate) {
        return new Usdt(amount.multiply(rate));
    }

    public Usdt negate() {
        return new Usdt(amount.negate());
    }

    public Usdt max(Usdt other) {
        return new Usdt(amount.max(other.amount));
    }

    /** 비율. 소수 8자리에서 반올림한다. */
    public BigDecimal ratioTo(Usdt base) {
        return amount.divide(base.amount, SCALE, RoundingMode.HALF_UP);
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public void requireNotNegative() {
        Assert.isTrue(!isNegative(), "금액은 음수일 수 없습니다");
    }

    @Override
    public int compareTo(Usdt other) {
        return amount.compareTo(other.amount);
    }
}
