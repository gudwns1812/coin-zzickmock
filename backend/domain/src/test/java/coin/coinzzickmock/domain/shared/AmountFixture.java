package coin.coinzzickmock.domain.shared;

import java.math.BigDecimal;

public final class AmountFixture {
    private AmountFixture() {
    }

    public static Usdt usdt(String amount) {
        return new Usdt(new BigDecimal(amount));
    }
}
