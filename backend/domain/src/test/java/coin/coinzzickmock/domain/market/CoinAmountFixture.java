package coin.coinzzickmock.domain.market;

import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;

public final class CoinAmountFixture {
    private CoinAmountFixture() {
    }

    public static CoinPrice price(String value) {
        return new CoinPrice(new Usdt(new BigDecimal(value)));
    }

    public static CoinQuantity quantity(String value) {
        return new CoinQuantity(new BigDecimal(value));
    }
}
