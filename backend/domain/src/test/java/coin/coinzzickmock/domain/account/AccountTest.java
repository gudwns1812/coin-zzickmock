package coin.coinzzickmock.domain.account;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static coin.coinzzickmock.domain.shared.AmountFixture.usdt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;

import coin.coinzzickmock.domain.coin.CoinFixture;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.market.MarketFixture;
import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.member.MemberFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AccountTest {
    private static final long ORDER_ID = 7L;
    private final Account account = AccountFixture.account();

    @Test
    void 계좌를_만들면_십만_USDT를_받는다() {
        Member member = MemberFixture.passwordMember();

        Account opened = Account.open(member, WEDNESDAY).account();

        assertThat(opened.getMember()).isSameAs(member);
        assertMoney(opened, "100000", "0", "0");
        assertThat(opened.availableBalance()).isEqualTo(usdt("100000"));
        assertThatNullPointerException().isThrownBy(() -> Account.open(null, WEDNESDAY));
    }

    @Test
    void 가입할_때_받은_돈도_내역에_남긴다() {
        OpenedAccount opened = Account.open(MemberFixture.passwordMember(), WEDNESDAY);
        BalanceChange change = opened.signUp();

        assertThat(change.getAccount()).isSameAs(opened.account());
        assertThat(change.getType()).isEqualTo(BalanceChangeType.SIGN_UP);
        assertThat(change.getAmount()).isEqualTo(usdt("100000"));
        assertThat(change.getBalanceAfter()).isEqualTo(usdt("100000"));
        assertThat(change.getOrderId()).isNull();
    }

    @Test
    void 사용_가능_금액은_잔고에서_포지션_증거금과_주문에_묶인_돈을_뺀_것이다() {
        account.applyOpen(MarginMode.CROSS, usdt("30000"), usdt("0"), ORDER_ID, WEDNESDAY);
        account.reserveForOrder(usdt("20000"));

        assertMoney(account, "100000", "30000", "20000");
        assertThat(account.availableBalance()).isEqualTo(usdt("50000"));
    }

    @Test
    void 사용_가능_금액까지만_주문에_묶을_수_있다() {
        account.reserveForOrder(usdt("60000"));

        assertThatExceptionOfType(InsufficientBalanceException.class)
                .isThrownBy(() -> account.reserveForOrder(usdt("40000.00000001")));
        account.reserveForOrder(usdt("40000"));

        assertMoney(account, "100000", "0", "100000");
    }

    @Test
    void 묶은_돈까지만_풀_수_있다() {
        account.reserveForOrder(usdt("100"));

        assertThatIllegalStateException().isThrownBy(() -> account.releaseOrder(usdt("100.01")));
        account.releaseOrder(usdt("40"));
        assertMoney(account, "100000", "0", "60");
        account.releaseOrder(usdt("60"));
        assertMoney(account, "100000", "0", "0");
    }

    @Test
    void 포지션을_열면_증거금을_쓰고_수수료를_낸다() {
        List<BalanceChange> changes = account.applyOpen(MarginMode.CROSS, usdt("10000"), usdt("50"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "99950", "10000", "0");
        assertThat(changes).singleElement().satisfies(change -> {
            assertThat(change.getAccount()).isSameAs(account);
            assertThat(change.getType()).isEqualTo(BalanceChangeType.FEE);
            assertThat(change.getAmount()).isEqualTo(usdt("-50"));
            assertThat(change.getBalanceAfter()).isEqualTo(usdt("99950"));
            assertThat(change.getOrderId()).isEqualTo(ORDER_ID);
            assertThat(change.getOccurredAt()).isEqualTo(WEDNESDAY);
        });
    }

    @Test
    void 증거금과_수수료를_합쳐_사용_가능_금액을_넘으면_열_수_없다() {
        assertThatExceptionOfType(InsufficientBalanceException.class)
                .isThrownBy(() -> account.applyOpen(MarginMode.CROSS, usdt("99950"), usdt("50.01"), ORDER_ID, WEDNESDAY));
        assertMoney(account, "100000", "0", "0");

        account.applyOpen(MarginMode.CROSS, usdt("99950"), usdt("50"), ORDER_ID, WEDNESDAY);
        assertThat(account.availableBalance()).isEqualTo(usdt("0"));
    }

    @Test
    void 포지션을_닫으면_증거금을_돌려받고_손익과_수수료를_따로_남긴다() {
        account.applyOpen(MarginMode.CROSS, usdt("10000"), usdt("0"), ORDER_ID, WEDNESDAY);

        List<BalanceChange> changes =
                account.applyClose(MarginMode.CROSS, usdt("5000"), usdt("4000"), usdt("28"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "104972", "6000", "0");
        assertThat(changes)
                .extracting(BalanceChange::getType, change -> change.getAmount(),
                        change -> change.getBalanceAfter(), BalanceChange::getOrderId)
                .containsExactly(tuple(BalanceChangeType.PNL, usdt("5000"), usdt("105000"), ORDER_ID),
                        tuple(BalanceChangeType.FEE, usdt("-28"), usdt("104972"), ORDER_ID));
    }

    @Test
    void 바뀐_금액이_없으면_내역도_남기지_않는다() {
        assertThat(account.applyOpen(MarginMode.CROSS, usdt("10"), usdt("0"), ORDER_ID, WEDNESDAY)).isEmpty();
        assertThat(account.applyClose(MarginMode.CROSS, usdt("0"), usdt("10"), usdt("0"), ORDER_ID, WEDNESDAY)).isEmpty();
    }

    @Test
    void 잔고보다_많이_잃어도_잔고는_0이고_내역에는_실제로_뺀_금액을_남긴다() {
        account.applyOpen(MarginMode.CROSS, usdt("10000"), usdt("0"), ORDER_ID, WEDNESDAY);

        List<BalanceChange> changes =
                account.applyClose(MarginMode.CROSS, usdt("-100000.5"), usdt("10000"), usdt("3"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "0", "0", "0");
        assertThat(changes).singleElement().satisfies(change -> {
            assertThat(change.getType()).isEqualTo(BalanceChangeType.PNL);
            assertThat(change.getAmount()).isEqualTo(usdt("-100000"));
        });
    }

    @Test
    void 남은_잔고가_수수료보다_적으면_남은_만큼만_내고_그만큼만_남긴다() {
        account.applyOpen(MarginMode.CROSS, usdt("10000"), usdt("0"), ORDER_ID, WEDNESDAY);

        List<BalanceChange> changes =
                account.applyClose(MarginMode.CROSS, usdt("-99998"), usdt("10000"), usdt("3"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "0", "0", "0");
        assertThat(changes)
                .extracting(BalanceChange::getType, change -> change.getAmount())
                .containsExactly(tuple(BalanceChangeType.PNL, usdt("-99998")), tuple(BalanceChangeType.FEE, usdt("-2")));
    }

    @Test
    void 손실로_묶인_돈이_모자라도_닫을_수_있고_사용_가능_금액은_음수가_된다() {
        account.applyOpen(MarginMode.CROSS, usdt("20000"), usdt("0"), ORDER_ID, WEDNESDAY);
        account.reserveForOrder(usdt("80000"));

        account.applyClose(MarginMode.CROSS, usdt("-50000"), usdt("20000"), usdt("0"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "50000", "0", "80000");
        assertThat(account.availableBalance()).isEqualTo(usdt("-30000"));
    }

    @Test
    void 돌려받을_증거금이_0이어도_닫을_수_있다() {
        account.applyOpen(MarginMode.CROSS, usdt("10"), usdt("0"), ORDER_ID, WEDNESDAY);

        account.applyClose(MarginMode.CROSS, usdt("1"), usdt("0"), usdt("0"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "100001", "10", "0");
    }

    @Test
    void 포지션에_쓴_증거금보다_많이_돌려받을_수_없다() {
        account.applyOpen(MarginMode.CROSS, usdt("10"), usdt("0"), ORDER_ID, WEDNESDAY);

        assertThatIllegalStateException()
                .isThrownBy(() -> account.applyClose(MarginMode.CROSS, usdt("0"), usdt("10.01"), usdt("0"), ORDER_ID, WEDNESDAY));
        assertMoney(account, "100000", "10", "0");
    }

    @Test
    void 레버리지를_바꿔_증거금이_달라져도_잔고는_그대로이다() {
        account.applyOpen(MarginMode.CROSS, usdt("10000"), usdt("0"), ORDER_ID, WEDNESDAY);

        account.applyMarginChange(MarginMode.CROSS, usdt("5000"));
        assertMoney(account, "100000", "15000", "0");
        account.applyMarginChange(MarginMode.CROSS, usdt("-12000"));
        assertMoney(account, "100000", "3000", "0");
        account.applyMarginChange(MarginMode.CROSS, usdt("0"));
        assertMoney(account, "100000", "3000", "0");
    }

    @Test
    void 사용_가능_금액보다_많이_증거금을_늘릴_수_없다() {
        account.applyOpen(MarginMode.CROSS, usdt("10000"), usdt("0"), ORDER_ID, WEDNESDAY);
        account.reserveForOrder(usdt("50000"));

        assertThatExceptionOfType(InsufficientBalanceException.class)
                .isThrownBy(() -> account.applyMarginChange(MarginMode.CROSS, usdt("40000.00000001")));
        account.applyMarginChange(MarginMode.CROSS, usdt("40000"));

        assertMoney(account, "100000", "50000", "50000");
    }

    @Test
    void 사용_가능_금액이_음수여도_증거금을_줄이거나_그대로_둘_수_있다() {
        account.applyOpen(MarginMode.CROSS, usdt("20000"), usdt("0"), ORDER_ID, WEDNESDAY);
        account.reserveForOrder(usdt("80000"));
        account.applyClose(MarginMode.CROSS, usdt("-50000"), usdt("10000"), usdt("0"), ORDER_ID, WEDNESDAY);

        account.applyMarginChange(MarginMode.CROSS, usdt("0"));
        account.applyMarginChange(MarginMode.CROSS, usdt("-5000"));

        assertMoney(account, "50000", "5000", "80000");
    }

    @Test
    void 증거금은_쓴_만큼까지만_줄일_수_있다() {
        account.applyOpen(MarginMode.CROSS, usdt("10"), usdt("0"), ORDER_ID, WEDNESDAY);

        assertThatIllegalStateException().isThrownBy(() -> account.applyMarginChange(MarginMode.CROSS, usdt("-10.00000001")));
        account.applyMarginChange(MarginMode.CROSS, usdt("-10"));

        assertMoney(account, "100000", "0", "0");
    }

    @Test
    void 교차에서_아무리_잃어도_격리에_맡긴_증거금은_남는다() {
        Usdt zero = usdt("0");
        account.applyOpen(MarginMode.ISOLATED, usdt("40000"), zero, ORDER_ID, WEDNESDAY);
        account.applyOpen(MarginMode.CROSS, usdt("50000"), zero, ORDER_ID, WEDNESDAY);

        List<BalanceChange> changes = account.applyClose(
                MarginMode.CROSS, usdt("-100000"), usdt("50000"), usdt("3"), ORDER_ID, WEDNESDAY);

        assertMoney(account, "40000", "40000", "0");
        assertThat(account.getIsolatedMargin()).isEqualTo(usdt("40000"));
        assertThat(changes).singleElement()
                .satisfies(change -> assertThat(change.getAmount()).isEqualTo(usdt("-60000")));

        account.applyClose(MarginMode.ISOLATED, usdt("-40000"), usdt("40000"), zero, ORDER_ID, WEDNESDAY);
        assertMoney(account, "0", "0", "0");
        assertThat(account.getIsolatedMargin()).isEqualTo(Usdt.ZERO);
    }

    @Test
    void 다른_교차_포지션의_증거금은_교차_손실로_잃을_수_있다() {
        Usdt zero = usdt("0");
        account.applyOpen(MarginMode.CROSS, usdt("10000"), zero, ORDER_ID, WEDNESDAY);
        account.applyOpen(MarginMode.CROSS, usdt("20000"), zero, ORDER_ID, WEDNESDAY);

        account.applyClose(MarginMode.CROSS, usdt("-100000"), usdt("10000"), zero, ORDER_ID, WEDNESDAY);

        assertMoney(account, "0", "20000", "0");
    }

    @Test
    void 격리와_교차의_증거금은_서로_대신_돌려받을_수_없다() {
        Usdt zero = usdt("0");
        account.applyOpen(MarginMode.ISOLATED, usdt("10"), zero, ORDER_ID, WEDNESDAY);
        account.applyOpen(MarginMode.CROSS, usdt("20"), zero, ORDER_ID, WEDNESDAY);

        assertThatIllegalStateException().isThrownBy(() ->
                account.applyClose(MarginMode.ISOLATED, zero, usdt("10.01"), zero, ORDER_ID, WEDNESDAY));
        assertThatIllegalStateException().isThrownBy(() ->
                account.applyClose(MarginMode.CROSS, zero, usdt("20.01"), zero, ORDER_ID, WEDNESDAY));
        account.applyMarginChange(MarginMode.ISOLATED, usdt("-4"));
        account.applyMarginChange(MarginMode.CROSS, usdt("5"));

        assertMoney(account, "100000", "31", "0");
        assertThat(account.getIsolatedMargin()).isEqualTo(usdt("6"));
    }

    @Test
    void 내역의_날짜는_한국_시각을_따른다() {
        Instant beforeMidnight = Instant.parse("2026-01-07T23:59:59+09:00");
        Instant midnight = beforeMidnight.plusSeconds(1);
        Usdt one = usdt("1");

        assertThat(account.applyOpen(MarginMode.CROSS, usdt("2"), one, ORDER_ID, beforeMidnight))
                .extracting(BalanceChange::getDate).containsExactly(LocalDate.of(2026, 1, 7));
        assertThat(account.applyOpen(MarginMode.CROSS, usdt("2"), one, ORDER_ID, midnight))
                .extracting(BalanceChange::getDate).containsExactly(LocalDate.of(2026, 1, 8));
    }

    @Test
    void 모든_내역에_일어난_일시를_남긴다() {
        Instant closedAt = WEDNESDAY.plusSeconds(60);
        Instant refilledAt = WEDNESDAY.plusSeconds(120);

        BalanceChange signUp = Account.open(MemberFixture.passwordMember(), WEDNESDAY).signUp();
        account.applyOpen(MarginMode.CROSS, usdt("1"), usdt("0"), ORDER_ID, WEDNESDAY);
        List<BalanceChange> closed = account.applyClose(MarginMode.CROSS, usdt("-5"), usdt("1"), usdt("1"), ORDER_ID, closedAt);
        BalanceChange refill = account.refill(refilledAt);

        assertThat(signUp.getOccurredAt()).isEqualTo(WEDNESDAY);
        assertThat(closed).extracting(BalanceChange::getOccurredAt).containsExactly(closedAt, closedAt);
        assertThat(refill.getOccurredAt()).isEqualTo(refilledAt);
    }

    @Test
    void 음수이거나_0인_금액은_거절한다() {
        Usdt zero = usdt("0");
        Usdt negative = usdt("-1");

        assertThatIllegalArgumentException().isThrownBy(() -> account.reserveForOrder(zero));
        assertThatIllegalArgumentException().isThrownBy(() -> account.releaseOrder(zero));
        assertThatIllegalArgumentException().isThrownBy(() -> account.applyOpen(MarginMode.CROSS, zero, zero, ORDER_ID, WEDNESDAY));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.applyOpen(MarginMode.CROSS, usdt("1"), negative, ORDER_ID, WEDNESDAY));
        account.applyOpen(MarginMode.CROSS, usdt("10"), zero, ORDER_ID, WEDNESDAY);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.applyClose(MarginMode.CROSS, zero, negative, zero, ORDER_ID, WEDNESDAY));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.applyClose(MarginMode.CROSS, zero, usdt("1"), negative, ORDER_ID, WEDNESDAY));
    }

    @Test
    void 리필하면_잔고가_십만_USDT가_된다() {
        lose("40000");

        BalanceChange change = account.refill(WEDNESDAY);

        assertMoney(account, "100000", "0", "0");
        assertThat(change.getType()).isEqualTo(BalanceChangeType.REFILL);
        assertThat(change.getAmount()).isEqualTo(usdt("40000"));
        assertThat(change.getBalanceAfter()).isEqualTo(usdt("100000"));
        assertThat(change.getOrderId()).isNull();
    }

    @Test
    void 잔고가_십만_USDT_이상이면_리필할_수_없고_횟수도_줄지_않는다() {
        assertThatIllegalStateException().isThrownBy(() -> account.refill(WEDNESDAY));

        assertThat(account.remainingRefillCount(WEDNESDAY)).isOne();
    }

    @Test
    void 열린_포지션이나_대기_주문이_있으면_리필할_수_없다() {
        lose("40000");
        account.reserveForOrder(usdt("1"));
        assertThatIllegalStateException().isThrownBy(() -> account.refill(WEDNESDAY));

        account.releaseOrder(usdt("1"));
        account.applyOpen(MarginMode.CROSS, usdt("1"), usdt("0"), ORDER_ID, WEDNESDAY);
        assertThatIllegalStateException().isThrownBy(() -> account.refill(WEDNESDAY));

        assertThat(account.remainingRefillCount(WEDNESDAY)).isOne();
    }

    @Test
    void 리필은_매주_한_번이고_한국_시각_월요일_0시에_다시_할_수_있다() {
        Instant sunday = Instant.parse("2026-01-11T23:59:59+09:00");
        Instant monday = sunday.plusSeconds(1);
        lose("1");
        account.refill(WEDNESDAY);
        lose("1");

        assertThat(account.remainingRefillCount(sunday)).isZero();
        assertThatIllegalStateException().isThrownBy(() -> account.refill(sunday));
        assertThat(account.remainingRefillCount(monday)).isOne();

        account.refill(monday);
        lose("1");
        assertThat(account.remainingRefillCount(monday)).isZero();
        assertThatIllegalStateException().isThrownBy(() -> account.refill(monday));
    }

    @Test
    void 쓰지_않은_리필_횟수는_다음_주로_넘어가지_않는다() {
        Instant nextWeek = Instant.parse("2026-01-14T12:00:00+09:00");

        assertThat(account.remainingRefillCount(nextWeek)).isOne();
    }

    @Test
    void 거래_설정의_기본값은_교차_10배이다() {
        TradingSetting setting = account.tradingSettingOf(MarketFixture.btcUsdt());

        assertThat(setting.getMarginMode()).isEqualTo(MarginMode.CROSS);
        assertThat(setting.getLeverage()).isEqualTo(10);
    }

    @Test
    void 최대_레버리지가_10배보다_낮은_시장의_기본값은_그_시장의_최대이다() {
        Market market = Market.register(CoinFixture.bitcoin(), MarketFixture.info("0.1", "0.01", "0.01", 5));

        assertThat(account.tradingSettingOf(market).getLeverage()).isEqualTo(5);
    }

    @Test
    void 거래_설정은_시장마다_따로_바꾼다() {
        Market btc = MarketFixture.btcUsdt();
        Market eth = MarketFixture.btcUsdt();

        account.changeMarginMode(btc, MarginMode.ISOLATED);
        account.changeLeverage(btc, 20);

        assertThat(account.tradingSettingOf(btc).getMarket()).isSameAs(btc);
        assertThat(account.tradingSettingOf(btc).getMarginMode()).isEqualTo(MarginMode.ISOLATED);
        assertThat(account.tradingSettingOf(btc).getLeverage()).isEqualTo(20);
        assertThat(account.tradingSettingOf(eth).getMarginMode()).isEqualTo(MarginMode.CROSS);
        assertThat(account.tradingSettingOf(eth).getLeverage()).isEqualTo(10);
        assertThat((List<?>) ReflectionTestUtils.getField(account, "tradingSettings")).hasSize(1);
    }

    @Test
    void 레버리지만_바꿔도_설정이_남는다() {
        Market market = MarketFixture.btcUsdt();

        account.changeLeverage(market, 20);

        assertThat(account.tradingSettingOf(market).getLeverage()).isEqualTo(20);
        assertThat(account.tradingSettingOf(market).getMarginMode()).isEqualTo(MarginMode.CROSS);
    }

    @Test
    void 시장의_최대_레버리지를_넘겨_설정할_수_없다() {
        Market market = MarketFixture.btcUsdt();

        assertThatIllegalArgumentException().isThrownBy(() -> account.changeLeverage(market, 51));

        assertThat(account.tradingSettingOf(market).getLeverage()).isEqualTo(10);
        assertThat((List<?>) ReflectionTestUtils.getField(account, "tradingSettings")).isEmpty();
    }

    private void lose(String amount) {
        account.applyOpen(MarginMode.CROSS, usdt("1"), usdt("0"), ORDER_ID, WEDNESDAY);
        account.applyClose(MarginMode.CROSS, usdt(amount).negate(), usdt("1"), usdt("0"), ORDER_ID, WEDNESDAY);
    }

    private static void assertMoney(Account account, String balance, String positionMargin, String orderMargin) {
        assertThat(account.getBalance()).isEqualTo(usdt(balance));
        assertThat(account.getPositionMargin()).isEqualTo(usdt(positionMargin));
        assertThat(account.getOrderMargin()).isEqualTo(usdt(orderMargin));
    }
}
