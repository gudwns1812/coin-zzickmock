package coin.coinzzickmock.domain.position;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.shared.Usdt;

public enum PositionSide {
    /** 가격이 오르면 이익 */
    LONG,
    /** 가격이 내리면 이익 */
    SHORT;

    /** 한 개를 들고 있을 때의 손익 */
    Usdt profitPerUnit(CoinPrice entryPrice, CoinPrice price) {
        return this == LONG ? price.value().minus(entryPrice.value()) : entryPrice.value().minus(price.value());
    }
}
