package coin.coinzzickmock.domain.position;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.AccountFixture;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.coin.CoinFixture;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PositionTest {
    private static final Instant LATER = WEDNESDAY.plusSeconds(60);
    private final Market market = MarketFixture.btcUsdt();

    @Test
    void 포지션을_열면_계좌의_거래_설정을_따른다() {
        Account account = AccountFixture.account();
        account.changeMarginMode(market, MarginMode.ISOLATED);
        account.changeLeverage(market, 20);

        Position position = Position.open(
                account, market, PositionSide.SHORT, quantity("2"), price("100"), usdt("0.1"), WEDNESDAY);

        assertThat(position.getAccount()).isSameAs(account);
        assertThat(position.getMarket()).isSameAs(market);
        assertThat(position.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(position.getMarginMode()).isEqualTo(MarginMode.ISOLATED);
        assertThat(position.getLeverage()).isEqualTo(20);
        assertThat(position.getStatus()).isEqualTo(PositionStatus.OPEN);
        assertThat(position.isOpen()).isTrue();
        assertThat(position.getQuantity()).isEqualTo(quantity("2"));
        assertThat(position.getEntryPrice()).isEqualTo(price("100"));
        assertThat(position.getClosedQuantity()).isEqualTo(CoinQuantity.ZERO);
        assertThat(position.getRealizedPnl()).isEqualTo(Usdt.ZERO);
        assertThat(position.getHistory().getOpenFee()).isEqualTo(usdt("0.1"));
        assertThat(position.getHistory().getCloseFee()).isEqualTo(Usdt.ZERO);
        assertThat(position.getHistory().getFundingCost()).isEqualTo(Usdt.ZERO);
        assertThat(position.getHistory().getOpenedAt()).isEqualTo(WEDNESDAY);
        assertThat(position.getHistory().getCloseResult()).isNull();
        assertThat(position.margin()).isEqualTo(usdt("10"));
    }

    @Test
    void 나눠_사면_진입가는_평균이_되고_일부를_닫아도_그대로이다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");

        Usdt added = position.increase(quantity("1"), price("120"), usdt("0.2"));

        assertThat(added).isEqualTo(usdt("12"));
        assertThat(position.getQuantity()).isEqualTo(quantity("2"));
        assertThat(position.getEntryPrice()).isEqualTo(price("110"));
        assertThat(position.getHistory().getOpenFee()).isEqualTo(usdt("0.2"));

        assertSettlement(position.reduce(quantity("1"), price("130"), usdt("0.3"), CloseReason.MANUAL, LATER), "20", "11");

        assertThat(position.getQuantity()).isEqualTo(quantity("1"));
        assertThat(position.getEntryPrice()).isEqualTo(price("110"));
        assertThat(position.getClosedQuantity()).isEqualTo(quantity("1"));
        assertThat(position.getRealizedPnl()).isEqualTo(usdt("20"));
        assertThat(position.getHistory().getCloseFee()).isEqualTo(usdt("0.3"));
        assertThat(position.isOpen()).isTrue();
        assertThat(position.getHistory().getCloseResult()).isNull();
    }

    /** 반올림하면 200.20000001이 되어 대기 주문이 증거금으로 묶어 둔 200.2보다 많아진다. */
    @Test
    void 진입가를_버림해_늘릴_때_새로_여는_증거금보다_많이_쓰지_않는다() {
        Position position = PositionFixture.position(
                market, PositionSide.LONG, MarginMode.CROSS, 1, "1", "100");

        Usdt added = position.increase(quantity("2"), price("100.1"), Usdt.ZERO);

        assertThat(position.getEntryPrice()).isEqualTo(price("100.06666666"));
        assertThat(added).isEqualTo(usdt("200.19999998"));
    }

    @Test
    void 롱은_오르면_벌고_숏은_내리면_번다() {
        Position longPosition = open(PositionSide.LONG, MarginMode.CROSS, "2", "100");
        Position shortPosition = open(PositionSide.SHORT, MarginMode.CROSS, "2", "100");

        assertThat(longPosition.unrealizedPnl(price("105"))).isEqualTo(usdt("10"));
        assertThat(longPosition.unrealizedPnl(price("95"))).isEqualTo(usdt("-10"));
        assertThat(shortPosition.unrealizedPnl(price("105"))).isEqualTo(usdt("-10"));
        assertThat(shortPosition.unrealizedPnl(price("95"))).isEqualTo(usdt("10"));
        assertThat(longPosition.getRealizedPnl()).isEqualTo(Usdt.ZERO);
        assertSettlement(shortPosition.reduce(quantity("2"), price("95"), usdt("0"), CloseReason.MANUAL, LATER), "10", "20");
    }

    @Test
    void 전부_닫으면_종료_결과가_정해진다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "4", "100");
        position.increase(quantity("1"), price("100"), usdt("1"));
        ReflectionTestUtils.setField(position.getHistory(), "fundingCost", usdt("2"));
        position.reduce(quantity("4"), price("110"), usdt("3"), CloseReason.TAKE_PROFIT, WEDNESDAY);

        position.reduce(quantity("1"), price("120"), usdt("4"), CloseReason.LIMIT_CLOSE, LATER);

        assertThat(position.getStatus()).isEqualTo(PositionStatus.CLOSED);
        assertThat(position.isOpen()).isFalse();
        assertThat(position.getQuantity()).isEqualTo(CoinQuantity.ZERO);
        assertThat(position.margin()).isEqualTo(Usdt.ZERO);
        assertThat(position.getClosedQuantity()).isEqualTo(quantity("5"));
        assertThat(position.getRealizedPnl()).isEqualTo(usdt("60"));
        CloseResult result = position.getHistory().getCloseResult();
        assertThat(result.closedAt()).isEqualTo(LATER);
        assertThat(result.averageExitPrice()).isEqualTo(price("112"));
        assertThat(result.netPnl()).isEqualTo(usdt("50"));
        assertThat(result.roi()).isEqualByComparingTo("1");
        assertThat(result.reason()).isEqualTo(CloseReason.LIMIT_CLOSE);
    }

    @Test
    void 닫힌_포지션은_다시_바꿀_수_없다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");
        position.reduce(quantity("1"), price("100"), usdt("0"), CloseReason.MANUAL, LATER);

        assertThatIllegalStateException().isThrownBy(() -> position.increase(quantity("1"), price("100"), usdt("0")));
        assertThatIllegalStateException().isThrownBy(
                () -> position.reduce(quantity("1"), price("100"), usdt("0"), CloseReason.MANUAL, LATER));
        assertThatIllegalStateException().isThrownBy(() -> position.changeLeverage(20, price("100")));
    }

    @Test
    void 가진_수량보다_많이_닫을_수_없다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");

        assertThatIllegalArgumentException().isThrownBy(
                () -> position.reduce(quantity("1.0001"), price("100"), usdt("0"), CloseReason.MANUAL, LATER))
                .withMessageContaining("가진 수량");

        assertThat(position.getQuantity()).isEqualTo(quantity("1"));
    }

    @Test
    void 닫는_수량은_단위에_맞아야_하지만_최소_주문_수량보다_적어도_된다() {
        Market bigMinimum = Market.register(CoinFixture.bitcoin(), MarketFixture.info("0.1", "0.01", "1", 50));
        Position position = PositionFixture.position(
                bigMinimum, PositionSide.LONG, MarginMode.CROSS, 10, "1", "100");

        assertThatIllegalArgumentException().isThrownBy(
                () -> position.reduce(quantity("0"), price("100"), usdt("0"), CloseReason.MANUAL, LATER));
        assertThatIllegalArgumentException().isThrownBy(
                () -> position.reduce(quantity("0.005"), price("100"), usdt("0"), CloseReason.MANUAL, LATER));
        position.reduce(quantity("0.99"), price("100"), usdt("0"), CloseReason.MANUAL, LATER);
        position.reduce(quantity("0.01"), price("100"), usdt("0"), CloseReason.MANUAL, LATER);

        assertThat(position.isOpen()).isFalse();
    }

    @Test
    void 격리는_급락해도_닫는_만큼의_증거금까지만_잃는다() {
        Position position = open(PositionSide.LONG, MarginMode.ISOLATED, "2", "100");

        assertSettlement(position.reduce(quantity("1"), price("90.1"), usdt("0"), CloseReason.MANUAL, LATER), "-9.9", "10");
        assertSettlement(position.reduce(quantity("1"), price("80"), usdt("0"), CloseReason.LIQUIDATION, LATER), "-10", "10");

        assertThat(position.getRealizedPnl()).isEqualTo(usdt("-19.9"));
        assertThat(position.getHistory().getCloseResult().netPnl()).isEqualTo(usdt("-19.9"));
        assertThat(position.getHistory().getCloseResult().averageExitPrice()).isEqualTo(price("85.05"));
    }

    @Test
    void 격리를_일부만_닫으면_전체가_아니라_닫는_만큼의_증거금까지만_잃는다() {
        Position position = open(PositionSide.LONG, MarginMode.ISOLATED, "2", "100");

        assertSettlement(position.reduce(quantity("1"), price("80"), usdt("0"), CloseReason.MANUAL, LATER), "-10", "10");
    }

    @Test
    void 평균_진입가는_소수_8자리에서_버린다() {
        Position twoThirds = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");
        Position oneThird = open(PositionSide.LONG, MarginMode.CROSS, "2", "100");

        twoThirds.increase(quantity("2"), price("101"), usdt("0"));
        oneThird.increase(quantity("1"), price("101"), usdt("0"));

        assertThat(twoThirds.getEntryPrice()).isEqualTo(price("100.66666666"));
        assertThat(oneThird.getEntryPrice()).isEqualTo(price("100.33333333"));
    }

    @Test
    void 손익은_소수_8자리에서_반올림한다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");
        position.increase(quantity("2"), price("101"), usdt("0"));

        // 0.33333333 x 0.5 = 0.166666665
        assertThat(position.reduce(quantity("0.5"), price("101"), usdt("0"), CloseReason.MANUAL, LATER).pnl())
                .isEqualTo(usdt("0.16666667"));
    }

    @Test
    void 평균_종료가와_수익률은_소수_8자리에서_반올림한다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "3", "100");
        position.reduce(quantity("1"), price("100"), usdt("0"), CloseReason.MANUAL, LATER);
        position.reduce(quantity("2"), price("100.1"), usdt("0"), CloseReason.MANUAL, LATER);

        // 300.2 / 3, 0.2 / 30
        assertThat(position.getHistory().getCloseResult().averageExitPrice()).isEqualTo(price("100.06666667"));
        assertThat(position.getHistory().getCloseResult().roi()).isEqualByComparingTo("0.00666667");

        Position roundedDown = open(PositionSide.LONG, MarginMode.CROSS, "3", "100");
        roundedDown.reduce(quantity("2"), price("100"), usdt("0"), CloseReason.MANUAL, LATER);
        roundedDown.reduce(quantity("1"), price("100.1"), usdt("0"), CloseReason.MANUAL, LATER);

        // 300.1 / 3, 0.1 / 30
        assertThat(roundedDown.getHistory().getCloseResult().averageExitPrice()).isEqualTo(price("100.03333333"));
        assertThat(roundedDown.getHistory().getCloseResult().roi()).isEqualByComparingTo("0.00333333");
    }

    @Test
    void 교차는_증거금보다_많이_잃을_수_있다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");

        assertSettlement(position.reduce(quantity("1"), price("80"), usdt("0"), CloseReason.LIQUIDATION, LATER), "-20", "10");
    }

    @Test
    void 레버리지를_낮추면_증거금이_늘고_높이면_줄어든다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");

        assertThat(position.changeLeverage(5, price("100"))).isEqualTo(usdt("10"));
        assertThat(position.margin()).isEqualTo(usdt("20"));
        assertThat(position.changeLeverage(50, price("100"))).isEqualTo(usdt("-18"));
        assertThat(position.getLeverage()).isEqualTo(50);
        assertThatIllegalArgumentException().isThrownBy(() -> position.changeLeverage(51, price("100")));
        assertThat(position.getLeverage()).isEqualTo(50);
    }

    @Test
    void 격리는_바로_청산될_만큼_레버리지를_높일_수_없다() {
        // 199에 1배로 연 롱은 2배가 되면 100에서 남은 돈과 유지 증거금이 모두 0.5이다
        Position position = PositionFixture.position(
                market, PositionSide.LONG, MarginMode.ISOLATED, 1, "1", "199");

        assertThatIllegalStateException().isThrownBy(() -> position.changeLeverage(2, price("99.9")));
        assertThat(position.getLeverage()).isEqualTo(1);
        assertThat(position.margin()).isEqualTo(usdt("199"));
        assertThat(position.changeLeverage(2, price("100"))).isEqualTo(usdt("-99.5"));
    }

    @Test
    void 격리_숏도_바로_청산될_만큼_레버리지를_높일_수_없다() {
        Position position = PositionFixture.position(
                market, PositionSide.SHORT, MarginMode.ISOLATED, 1, "1", "100");

        assertThatIllegalStateException().isThrownBy(() -> position.changeLeverage(2, price("149.5")));
        assertThat(position.changeLeverage(2, price("149"))).isEqualTo(usdt("-50"));
    }

    @Test
    void 이미_청산될_만큼_잃은_격리도_레버리지를_낮추거나_그대로_둘_수_있다() {
        Position position = open(PositionSide.LONG, MarginMode.ISOLATED, "1", "100");

        assertThat(position.changeLeverage(10, price("50"))).isEqualTo(Usdt.ZERO);
        assertThat(position.changeLeverage(9, price("50"))).isEqualTo(usdt("1.11111112"));
    }

    @Test
    void 교차는_많이_잃고_있어도_레버리지를_높일_수_있다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");

        assertThat(position.changeLeverage(50, price("50"))).isEqualTo(usdt("-8"));
    }

    @Test
    void 나누어떨어지지_않는_증거금은_소수_8자리에서_올림한다() {
        Position position = PositionFixture.position(
                market, PositionSide.LONG, MarginMode.CROSS, 3, "1", "100");

        assertThat(position.margin()).isEqualTo(usdt("33.33333334"));
    }

    @Test
    void 잘못된_수량과_수수료는_거절한다() {
        Position position = open(PositionSide.LONG, MarginMode.CROSS, "1", "100");
        CoinQuantity one = quantity("1");
        CoinQuantity offStep = quantity("0.00001");
        CoinPrice price = price("100");
        Usdt negative = usdt("-1");

        assertThatIllegalArgumentException().isThrownBy(() -> openWith(offStep, price, Usdt.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> openWith(one, price, negative));
        assertThatIllegalArgumentException().isThrownBy(() -> position.increase(offStep, price, Usdt.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> position.increase(one, price, negative));
        assertThatIllegalArgumentException().isThrownBy(
                () -> position.reduce(one, price, negative, CloseReason.MANUAL, LATER));
        assertThatNullPointerException().isThrownBy(() -> position.reduce(one, price, Usdt.ZERO, null, LATER));
        assertThatNullPointerException().isThrownBy(
                () -> position.reduce(one, price, Usdt.ZERO, CloseReason.MANUAL, null));
        assertThat(position.getQuantity()).isEqualTo(one);
    }

    private void openWith(CoinQuantity quantity, CoinPrice price, Usdt fee) {
        Position.open(AccountFixture.account(), market, PositionSide.LONG, quantity, price, fee, WEDNESDAY);
    }

    private Position open(PositionSide side, MarginMode marginMode, String quantity, String price) {
        return PositionFixture.position(market, side, marginMode, 10, quantity, price);
    }

    private static void assertSettlement(CloseSettlement settlement, String pnl, String margin) {
        assertThat(settlement.pnl()).isEqualTo(usdt(pnl));
        assertThat(settlement.margin()).isEqualTo(usdt(margin));
    }
}
