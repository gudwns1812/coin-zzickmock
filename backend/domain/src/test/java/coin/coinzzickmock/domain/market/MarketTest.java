package coin.coinzzickmock.domain.market;

import static coin.coinzzickmock.domain.market.CoinAmountFixture.price;
import static coin.coinzzickmock.domain.market.CoinAmountFixture.quantity;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.coin.Coin;
import coin.coinzzickmock.domain.coin.CoinFixture;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MarketTest {
    private final Market market = MarketFixture.btcUsdt();

    @Test
    void 등록한_시장은_바로_거래할_수_있다() {
        Coin coin = CoinFixture.bitcoin();

        Market registered = Market.register(coin, MarketFixture.btcUsdtInfo());

        assertThat(registered.getCoin()).isSameAs(coin);
        assertThat(registered.getSymbol()).isEqualTo("BTCUSDT");
        assertThat(registered.getPriceStep()).isEqualTo(price("0.1"));
        assertThat(registered.getQuantityStep()).isEqualTo(quantity("0.0001"));
        assertThat(registered.getMinQuantity()).isEqualTo(quantity("0.0001"));
        assertThat(registered.getMaxLeverage()).isEqualTo(50);
        assertThat(registered.getFundingSchedule()).isEqualTo(FundingSchedule.everyEightHours());
        assertThat(registered.getStatus()).isEqualTo(MarketStatus.ACTIVE);
        assertThat(registered.isActive()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0.01, 0.01, 50",
            "0.1, 0, 0.01, 50",
            "0.1, 0.01, 0, 50",
            "0.1, 0.01, 0.015, 50",
            "0.1, 0.01, 0.01, 0"
    })
    void 잘못된_단위나_레버리지로_등록할_수_없다(String priceStep, String quantityStep, String minQuantity, int maxLeverage) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> MarketFixture.info(priceStep, quantityStep, minQuantity, maxLeverage));
    }

    @Test
    void 시장_심볼은_코인_심볼에_USDT를_붙인_것이다() {
        Coin ethereum = Coin.register("ETH", CoinFixture.bitcoinInfo());

        assertThat(Market.register(ethereum, MarketFixture.btcUsdtInfo()).getSymbol()).isEqualTo("ETHUSDT");
    }

    @Test
    void 가격과_수량_단위는_소수_8자리까지_쓸_수_있다() {
        assertThatCode(() -> MarketFixture.info("0.000000010", "0.000000010", "0.00000001", 50)).doesNotThrowAnyException();
        assertThatIllegalArgumentException().isThrownBy(() -> MarketFixture.info("0.000000001", "0.01", "0.01", 50));
        assertThatIllegalArgumentException().isThrownBy(() -> MarketFixture.info("0.1", "0.000000001", "0.01", 50));
    }

    @Test
    void 정산_일정_없이_등록할_수_없다() {
        assertThatNullPointerException()
                .isThrownBy(() -> MarketFixture.info("0.1", "0.01", "0.01", 50, null));
    }

    @Test
    void 최대_레버리지가_1배인_시장을_등록할_수_있다() {
        assertThat(MarketFixture.info("0.1", "0.01", "0.01", 1).maxLeverage()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.1", "100000", "100000.10"})
    void 가격_단위에_맞는_가격을_받는다(String value) {
        assertThatCode(() -> market.validatePrice(price(value))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.05", "100000.11"})
    void 단위에_맞지_않는_가격은_거절한다(String value) {
        CoinPrice price = price(value);

        assertThatIllegalArgumentException().isThrownBy(() -> market.validatePrice(price));
    }

    @Test
    void 최소_수량보다_적거나_단위에_맞지_않는_수량은_거절한다() {
        Market minimumAboveStep = Market.register(CoinFixture.bitcoin(), MarketFixture.info("0.1", "0.01", "0.05", 50));

        assertThatCode(() -> minimumAboveStep.validateQuantity(quantity("0.05"))).doesNotThrowAnyException();
        assertThatCode(() -> minimumAboveStep.validateQuantity(quantity("0.06"))).doesNotThrowAnyException();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> minimumAboveStep.validateQuantity(quantity("0.04")))
                .withMessageContaining("최소 주문 수량");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> minimumAboveStep.validateQuantity(quantity("0.055")))
                .withMessageContaining("수량 단위");
    }

    @ParameterizedTest
    @CsvSource({"0.12345, 0.1234", "0.1234, 0.1234", "0.00009, 0", "0, 0"})
    void 수량을_단위에_맞게_잘라_준다(String quantity, String expected) {
        assertThat(market.roundDownQuantity(new BigDecimal(quantity))).isEqualTo(quantity(expected));
    }

    @Test
    void 단위가_10의_거듭제곱이_아니어도_맞게_계산한다() {
        Market oddSteps = Market.register(CoinFixture.bitcoin(), MarketFixture.info("0.5", "0.05", "0.05", 50));

        assertThatIllegalArgumentException().isThrownBy(() -> oddSteps.validatePrice(price("0.7")));
        assertThat(oddSteps.roundDownQuantity(new BigDecimal("0.12"))).isEqualTo(quantity("0.10"));
    }

    @Test
    void 음수_수량은_자를_수_없다() {
        assertThatIllegalArgumentException().isThrownBy(() -> market.roundDownQuantity(new BigDecimal("-0.00001")));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 20, 50, 125})
    void 레버리지는_1배부터_그_시장의_최대까지_쓸_수_있다(int maxLeverage) {
        Market limited = Market.register(CoinFixture.bitcoin(), MarketFixture.info("0.1", "0.01", "0.01", maxLeverage));

        assertThatCode(() -> limited.validateLeverage(1)).doesNotThrowAnyException();
        assertThatCode(() -> limited.validateLeverage(maxLeverage)).doesNotThrowAnyException();
        assertThatIllegalArgumentException().isThrownBy(() -> limited.validateLeverage(0));
        assertThatIllegalArgumentException().isThrownBy(() -> limited.validateLeverage(maxLeverage + 1));
    }

    @Test
    void 거래를_중지하고_다시_시작한다() {
        market.suspend();
        assertThat(market.getStatus()).isEqualTo(MarketStatus.SUSPENDED);
        assertThat(market.isActive()).isFalse();
        assertThatIllegalStateException().isThrownBy(market::suspend);

        market.resume();
        assertThat(market.isActive()).isTrue();
        assertThatIllegalStateException().isThrownBy(market::resume);
    }

    @Test
    void 자기_일정에_따라_다음_정산_시각을_알려_준다() {
        assertThat(market.nextFundingAt(Instant.parse("2026-01-01T00:00:00+09:00")))
                .isEqualTo(Instant.parse("2026-01-01T01:00:00+09:00"));

        Market everyFourHours = Market.register(CoinFixture.bitcoin(),
                MarketFixture.info("0.1", "0.01", "0.01", 50, new FundingSchedule(4, 0)));
        assertThat(everyFourHours.nextFundingAt(Instant.parse("2026-01-01T00:00:00+09:00")))
                .isEqualTo(Instant.parse("2026-01-01T04:00:00+09:00"));
    }
}
