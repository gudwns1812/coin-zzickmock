package coin.coinzzickmock.domain.position;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** 199에 2배로 연 롱 1개는 증거금이 99.5이고, 100이 되면 남은 돈과 유지 증거금이 모두 0.5이다. */
class LiquidationPolicyTest {
    private final LiquidationPolicy policy = new LiquidationPolicy();
    private final Market btc = MarketFixture.btcUsdt();
    private final Market eth = MarketFixture.btcUsdt();

    @Test
    void 격리는_남은_돈이_유지_증거금보다_적어지면_잔고가_많아도_청산한다() {
        Position position = open(btc, MarginMode.ISOLATED);

        assertThat(find("100000", List.of(position), "100", "1")).isEmpty();
        assertThat(find("100000", List.of(position), "99.9", "1")).containsSame(position);
    }

    @Test
    void 교차는_잔고까지_써서_버티다가_유지_증거금보다_적어지면_청산한다() {
        Position position = open(btc, MarginMode.CROSS);

        assertThat(find("99.5", List.of(position), "100", "1")).isEmpty();
        assertThat(find("99.49", List.of(position), "100", "1")).containsSame(position);
        assertThat(find("100000", List.of(position), "1", "1")).isEmpty();
    }

    @Test
    void 교차는_격리에_맡긴_증거금을_쓰지_못하고_격리의_손익도_보지_않는다() {
        Position cross = open(btc, MarginMode.CROSS);
        Position isolated = open(eth, MarginMode.ISOLATED);

        assertThat(find("199", List.of(cross, isolated), "100", "300")).isEmpty();
        assertThat(find("198.99", List.of(cross, isolated), "100", "300")).containsSame(cross);
    }

    @Test
    void 교차_포지션끼리는_손익과_유지_증거금을_합쳐서_본다() {
        Position losing = open(btc, MarginMode.CROSS);
        Position winning = open(eth, MarginMode.CROSS);

        // 손익 -99 + 1, 유지 증거금 0.5 + 1
        assertThat(find("99.5", List.of(losing, winning), "100", "200")).isEmpty();
        assertThat(find("99.49", List.of(losing, winning), "100", "200")).containsSame(losing);
        assertThat(find("99.49", List.of(winning, losing), "100", "200")).containsSame(losing);
    }

    @Test
    void 가장_위험한_포지션은_손실_금액이_아니라_유지_증거금에_대한_비율로_고른다() {
        // 남은 돈 / 유지 증거금: 큰 포지션 100 / 50 = 2, 작은 포지션 0.5 / 0.5 = 1
        Position big = PositionFixture.position(btc, PositionSide.LONG, MarginMode.CROSS, 2, "100", "198");
        Position small = open(eth, MarginMode.CROSS);

        assertThat(big.unrealizedPnl(price("100"))).isLessThan(small.unrealizedPnl(price("100")));
        assertThat(find("0", List.of(big, small), "100", "100")).containsSame(small);
    }

    @Test
    void 남은_돈이_많아도_유지_증거금에_비해_적으면_더_위험하다() {
        // 남은 돈 / 유지 증거금: 100 / 50 = 2, 5 / 0.5 = 10
        Position big = PositionFixture.position(btc, PositionSide.LONG, MarginMode.CROSS, 2, "100", "198");
        Position small = PositionFixture.position(eth, PositionSide.LONG, MarginMode.CROSS, 2, "1", "190");

        assertThat(find("0", List.of(small, big), "100", "100")).containsSame(big);
    }

    @Test
    void 손실이_적어도_맡긴_증거금이_적으면_더_위험할_수_있다() {
        // 남은 돈 / 유지 증거금: 1.02 / 0.5 = 2.04, 1.5 / 0.5 = 3
        Position thin = PositionFixture.position(btc, PositionSide.LONG, MarginMode.CROSS, 50, "1", "101");
        Position thick = PositionFixture.position(eth, PositionSide.LONG, MarginMode.CROSS, 2, "1", "197");

        assertThat(find("0", List.of(thick, thin), "100", "100")).containsSame(thin);
    }

    @Test
    void 유지_증거금은_수량에_비례한다() {
        Position position = PositionFixture.position(btc, PositionSide.LONG, MarginMode.ISOLATED, 2, "100", "199");

        assertThat(find("0", List.of(position), "100", "1")).isEmpty();
        assertThat(find("0", List.of(position), "99.9", "1")).containsSame(position);
    }

    @Test
    void 격리와_교차가_모두_위험하면_격리부터_고른다() {
        Position cross = open(btc, MarginMode.CROSS);
        Position isolated = open(eth, MarginMode.ISOLATED);

        assertThat(find("0", List.of(cross, isolated), "1", "99")).containsSame(isolated);
    }

    @Test
    void 위험한_격리가_여러_개이면_가장_위험한_것을_고른다() {
        Position lessDangerous = open(btc, MarginMode.ISOLATED);
        Position moreDangerous = open(eth, MarginMode.ISOLATED);

        assertThat(find("0", List.of(lessDangerous, moreDangerous), "99", "98")).containsSame(moreDangerous);
        assertThat(find("0", List.of(moreDangerous, lessDangerous), "99", "98")).containsSame(moreDangerous);
    }

    @Test
    void 숏은_가격이_오르면_청산한다() {
        Position position = PositionFixture.position(btc, PositionSide.SHORT, MarginMode.ISOLATED, 2, "1", "100");

        assertThat(find("0", List.of(position), "149", "1")).isEmpty();
        assertThat(find("0", List.of(position), "149.5", "1")).containsSame(position);
    }

    @Test
    void 닫힌_포지션은_보지_않고_열린_포지션이_없으면_청산할_것도_없다() {
        Position closed = open(btc, MarginMode.CROSS);
        closed.reduce(quantity("1"), price("199"), Usdt.ZERO, CloseReason.MANUAL, WEDNESDAY);

        assertThat(policy.findTarget(Usdt.ZERO, List.of(closed), Map.of())).isEmpty();
        assertThat(policy.findTarget(Usdt.ZERO, List.of(), Map.of())).isEmpty();
    }

    @Test
    void 평가_가격이_빠진_시장이_있으면_판정하지_않는다() {
        Position position = open(btc, MarginMode.CROSS);

        assertThatNullPointerException().isThrownBy(
                () -> policy.findTarget(Usdt.ZERO, List.of(position), Map.of()))
                .withMessage("평가 가격이 없습니다");
    }

    private Optional<Position> find(String balance, List<Position> positions, String btcPrice, String ethPrice) {
        return policy.findTarget(usdt(balance), positions, Map.of(btc, price(btcPrice), eth, price(ethPrice)));
    }

    private static Position open(Market market, MarginMode marginMode) {
        return PositionFixture.position(market, PositionSide.LONG, marginMode, 2, "1", "199");
    }
}
