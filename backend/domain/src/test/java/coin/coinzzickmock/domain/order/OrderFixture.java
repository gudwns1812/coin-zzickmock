package coin.coinzzickmock.domain.order;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;

public final class OrderFixture {
    private OrderFixture() {
    }

    public static OrderSize size(String quantity) {
        return OrderSize.ofQuantity(quantity(quantity));
    }
}
