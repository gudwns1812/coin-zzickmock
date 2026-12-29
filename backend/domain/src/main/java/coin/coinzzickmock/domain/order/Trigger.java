package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.position.PositionSide;
import jakarta.persistence.Embeddable;
import java.util.Objects;

@Embeddable
public record Trigger(TriggerType type, CoinPrice price, boolean closeAll) {
    public Trigger {
        Objects.requireNonNull(type);
        Objects.requireNonNull(price);
    }

    boolean isReached(PositionSide side, CoinPrice markPrice) {
        boolean rising = (type == TriggerType.TAKE_PROFIT) == (side == PositionSide.LONG);
        int compared = markPrice.value().compareTo(price.value());

        return rising ? compared >= 0 : compared <= 0;
    }
}
