package coin.coinzzickmock.domain.position;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** 포지션이 완전히 닫혀야 정해지는 값. 일부만 채워지지 않도록 한꺼번에 만든다. */
@Embeddable
public record CloseResult(
        Instant closedAt,
        CoinPrice averageExitPrice,
        Usdt netPnl,
        BigDecimal roi,
        CloseReason reason
) {
    public CloseResult {
        Objects.requireNonNull(closedAt);
        Objects.requireNonNull(averageExitPrice);
        Objects.requireNonNull(netPnl);
        Objects.requireNonNull(roi);
        Objects.requireNonNull(reason);
    }
}
