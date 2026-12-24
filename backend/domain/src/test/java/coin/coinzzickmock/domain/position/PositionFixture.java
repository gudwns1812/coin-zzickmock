package coin.coinzzickmock.domain.position;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.shared.Usdt;

public final class PositionFixture {
    private PositionFixture() {
    }

    /** 수수료 없이 연다. */
    public static Position position(
            Market market, PositionSide side, MarginMode marginMode, int leverage, String quantity, String price) {
        Account account = AccountFixture.account();
        account.changeMarginMode(market, marginMode);
        account.changeLeverage(market, leverage);
        return Position.open(account, market, side, quantity(quantity), price(price), Usdt.ZERO, WEDNESDAY);
    }
}
