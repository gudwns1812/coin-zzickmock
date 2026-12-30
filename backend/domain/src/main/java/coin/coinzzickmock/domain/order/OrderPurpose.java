package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.position.PositionSide;

public enum OrderPurpose {
    OPEN,
    CLOSE,
    LIQUIDATION;

    /** 사는 주문은 지정가 이하에서, 파는 주문은 지정가 이상에서 체결한다. */
    boolean isExecutable(PositionSide side, CoinPrice limitPrice, CoinPrice price) {
        boolean buying = (this == OPEN) == (side == PositionSide.LONG);
        int compared = price.value().compareTo(limitPrice.value());

        return buying ? compared <= 0 : compared >= 0;
    }
}
