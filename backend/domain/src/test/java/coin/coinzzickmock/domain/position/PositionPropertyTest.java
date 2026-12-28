package coin.coinzzickmock.domain.position;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class PositionPropertyTest {
    private static final Usdt FEE = usdt("0.01");

    /** 어긋나면 포지션이 없는데도 증거금이 남아 리필할 수 없게 된다. */
    @Property
    void 계좌의_증거금은_언제나_포지션의_증거금과_같고_전부_닫으면_0이_된다(
            @ForAll("trades") List<Trade> trades, @ForAll PositionSide side, @ForAll MarginMode marginMode) {
        Market market = MarketFixture.btcUsdt();
        Account account = AccountFixture.account();
        account.changeMarginMode(market, marginMode);
        Position position = Position.open(account, market, side, quantity("0.0100"), price("333.3"), FEE, WEDNESDAY);
        account.applyOpen(position.getMarginMode(), position.margin(), FEE, 1L, WEDNESDAY);

        for (Trade trade : trades) {
            trade.run(account, position);
            assertThat(account.getPositionMargin()).isEqualTo(position.margin());
            assertThat(account.getIsolatedMargin()).isEqualTo(
                    marginMode == MarginMode.ISOLATED ? position.margin() : Usdt.ZERO);
        }
        close(account, position, position.getQuantity(), price("333.3"));

        assertThat(account.getPositionMargin()).isEqualTo(Usdt.ZERO);
        assertThat(account.getIsolatedMargin()).isEqualTo(Usdt.ZERO);
        assertThat(account.getBalance().minus(Account.INITIAL_BALANCE))
                .isEqualTo(position.getHistory().getCloseResult().netPnl());
    }

    @Property
    void 격리는_어떤_가격에_닫아도_증거금보다_많이_잃지_않는다(
            @ForAll("prices") CoinPrice price, @ForAll PositionSide side) {
        Position position = PositionFixture.position(
                MarketFixture.btcUsdt(), side, MarginMode.ISOLATED, 7, "0.03", "333.3");
        Usdt margin = position.margin();
        Usdt unrealized = position.unrealizedPnl(price);

        CloseSettlement settlement = position.reduce(position.getQuantity(), price, FEE, CloseReason.LIQUIDATION, WEDNESDAY);

        assertThat(settlement.pnl()).isEqualTo(unrealized.max(margin.negate()));
    }

    @Provide
    Arbitrary<List<Trade>> trades() {
        Arbitrary<CoinQuantity> quantities = Arbitraries.integers().between(1, 300).map(n -> new CoinQuantity(BigDecimal.valueOf(n, 4)));
        Arbitrary<Trade> increase = Combinators.combine(quantities, prices()).as((quantity, price) -> (account, position) ->
                account.applyOpen(position.getMarginMode(), position.increase(quantity, price, FEE), FEE, 1L, WEDNESDAY));
        Arbitrary<Trade> reduce = Combinators.combine(quantities, prices()).as((quantity, price) -> (account, position) -> {
            if (quantity.compareTo(position.getQuantity()) < 0) {
                close(account, position, quantity, price);
            }
        });
        Arbitrary<Trade> changeLeverage = Arbitraries.integers().between(1, 50).map(leverage -> (account, position) ->
                account.applyMarginChange(position.getMarginMode(), position.changeLeverage(leverage, position.getEntryPrice())));
        return Arbitraries.oneOf(increase, reduce, changeLeverage).list().ofMaxSize(30);
    }

    @Provide
    Arbitrary<CoinPrice> prices() {
        return Arbitraries.integers().between(1, 10000).map(n -> new CoinPrice(new Usdt(BigDecimal.valueOf(n, 1))));
    }

    private static void close(Account account, Position position, CoinQuantity quantity, CoinPrice price) {
        CloseSettlement settlement = position.reduce(quantity, price, FEE, CloseReason.MANUAL, WEDNESDAY);
        account.applyClose(position.getMarginMode(), settlement.pnl(), settlement.margin(), FEE, 1L, WEDNESDAY);
    }

    private interface Trade {
        void run(Account account, Position position);
    }
}
