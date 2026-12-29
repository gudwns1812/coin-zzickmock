package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.util.Objects;

@Embeddable
public record Execution(CoinPrice price, Usdt fee, FeeType feeType, Instant executedAt) {
    public Execution {
        Objects.requireNonNull(price);
        Objects.requireNonNull(fee);
        Objects.requireNonNull(feeType);
        Objects.requireNonNull(executedAt);
    }

    static Execution of(CoinPrice price, CoinQuantity quantity, FeeType feeType, Instant now) {
        return new Execution(price, feeType.feeOf(price, quantity), feeType, now);
    }
}
