package coin.coinzzickmock.domain.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import coin.coinzzickmock.domain.coin.CoinFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.BigRange;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Scale;

/** 단위가 0.05나 0.3처럼 10의 거듭제곱이 아니어도 성립해야 한다. */
class MarketPropertyTest {
    /** 수량 = 단위 x n + 나머지이면, 잘라서 단위 x n이 남고 그 수량은 그대로 주문할 수 있다. */
    @Property
    void 자른_수량은_단위의_배수이고_그대로_주문할_수_있다(
            @ForAll @BigRange(min = "0.01", max = "10") @Scale(2) BigDecimal step,
            @ForAll @IntRange(min = 1, max = 100_000) int units,
            @ForAll @BigRange(min = "0", max = "1", maxIncluded = false) @Scale(4) BigDecimal remainder) {
        Market market = marketWithStep(step);
        BigDecimal onStep = step.multiply(BigDecimal.valueOf(units));

        CoinQuantity rounded = CoinQuantity.roundDown(
                onStep.add(step.multiply(remainder)), market.getQuantityStep());

        assertThat(rounded).isEqualTo(new CoinQuantity(onStep));
        assertThatCode(() -> market.validateQuantity(rounded)).doesNotThrowAnyException();
    }

    /** 단위의 배수는 받고, 배수에서 조금이라도 벗어나면 거절한다. */
    @Property
    void 단위의_배수만_받는다(
            @ForAll @BigRange(min = "0.01", max = "10") @Scale(2) BigDecimal step,
            @ForAll @IntRange(min = 1, max = 100_000) int units,
            @ForAll @BigRange(min = "0", max = "1", minIncluded = false, maxIncluded = false) @Scale(4) BigDecimal remainder) {
        Market market = marketWithStep(step);
        BigDecimal onStep = step.multiply(BigDecimal.valueOf(units));
        BigDecimal offStep = onStep.add(step.multiply(remainder));

        assertThatCode(() -> market.validatePrice(new CoinPrice(new Usdt(onStep)))).doesNotThrowAnyException();
        assertThatCode(() -> market.validateQuantity(new CoinQuantity(onStep))).doesNotThrowAnyException();
        assertThatIllegalArgumentException().isThrownBy(() -> market.validatePrice(new CoinPrice(new Usdt(offStep))));
        assertThatIllegalArgumentException().isThrownBy(() -> market.validateQuantity(new CoinQuantity(offStep)));
    }

    private static Market marketWithStep(BigDecimal step) {
        String text = step.toPlainString();
        return Market.register(CoinFixture.bitcoin(), MarketFixture.info(text, text, text, 50));
    }
}
