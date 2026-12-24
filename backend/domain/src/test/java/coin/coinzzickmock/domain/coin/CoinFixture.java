package coin.coinzzickmock.domain.coin;

public final class CoinFixture {
    private CoinFixture() {
    }

    public static Coin bitcoin() {
        return Coin.register("BTC", bitcoinInfo());
    }

    public static CoinInfo bitcoinInfo() {
        return new CoinInfo("비트코인", "Bitcoin", "최초의 암호화폐", "https://example.com/btc.png");
    }
}
