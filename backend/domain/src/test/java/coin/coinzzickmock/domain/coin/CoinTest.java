package coin.coinzzickmock.domain.coin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CoinTest {
    @Test
    void 심볼과_정보로_코인을_등록한다() {
        Coin coin = CoinFixture.bitcoin();

        assertThat(coin.getId()).isNull();
        assertThat(coin.getSymbol()).isEqualTo("BTC");
        assertThat(coin.getName()).isEqualTo("비트코인");
        assertThat(coin.getEnglishName()).isEqualTo("Bitcoin");
        assertThat(coin.getDescription()).isEqualTo("최초의 암호화폐");
        assertThat(coin.getLogoUrl()).isEqualTo("https://example.com/btc.png");
    }

    @Test
    void 정보를_고쳐도_심볼은_바뀌지_않는다() {
        Coin coin = CoinFixture.bitcoin();

        coin.updateInfo(new CoinInfo("새 이름", "New", "새 설명", "https://example.com/new.png"));

        assertThat(coin.getSymbol()).isEqualTo("BTC");
        assertThat(coin.getName()).isEqualTo("새 이름");
        assertThat(coin.getEnglishName()).isEqualTo("New");
        assertThat(coin.getDescription()).isEqualTo("새 설명");
        assertThat(coin.getLogoUrl()).isEqualTo("https://example.com/new.png");
    }

    @Test
    void 심볼에_숫자를_쓸_수_있다() {
        assertThat(Coin.register("1INCH", CoinFixture.bitcoinInfo()).getSymbol()).isEqualTo("1INCH");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "btc", "BTC ", "비트코인", "BTC-USDT"})
    void 영어_대문자와_숫자가_아닌_심볼은_거절한다(String symbol) {
        assertThatIllegalArgumentException().isThrownBy(() -> Coin.register(symbol, CoinFixture.bitcoinInfo()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void 이름과_설명과_로고는_비워_둘_수_없다(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CoinInfo(blank, "e", "d", "l"));
        assertThatIllegalArgumentException().isThrownBy(() -> new CoinInfo("n", blank, "d", "l"));
        assertThatIllegalArgumentException().isThrownBy(() -> new CoinInfo("n", "e", blank, "l"));
        assertThatIllegalArgumentException().isThrownBy(() -> new CoinInfo("n", "e", "d", blank));
    }
}
