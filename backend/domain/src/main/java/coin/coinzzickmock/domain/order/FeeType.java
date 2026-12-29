package coin.coinzzickmock.domain.order;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;

public enum FeeType {
    TAKER("0.0005"),
    MAKER("0.00015");

    private final BigDecimal rate;

    FeeType(String rate) {
        this.rate = new BigDecimal(rate);
    }

    public Usdt feeOf(CoinPrice price, CoinQuantity quantity) {
        return price.multiply(quantity).multiply(rate);
    }

    BigDecimal rate() {
        return rate;
    }
}
