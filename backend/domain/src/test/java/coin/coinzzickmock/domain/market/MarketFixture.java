package coin.coinzzickmock.domain.market;

import coin.coinzzickmock.domain.coin.CoinFixture;
import java.math.BigDecimal;

public final class MarketFixture {
    private MarketFixture() {
    }

    /** 가격 단위 0.1, 수량 단위와 최소 수량 0.0001, 최대 50배 */
    public static Market btcUsdt() {
        return Market.register(CoinFixture.bitcoin(), btcUsdtInfo());
    }

    public static MarketRegisterInfo btcUsdtInfo() {
        return info("0.1", "0.0001", "0.0001", 50);
    }

    public static MarketRegisterInfo info(String priceStep, String quantityStep, String minQuantity, int maxLeverage) {
        return info(priceStep, quantityStep, minQuantity, maxLeverage, FundingSchedule.everyEightHours());
    }

    public static MarketRegisterInfo info(String priceStep, String quantityStep, String minQuantity, int maxLeverage,
            FundingSchedule fundingSchedule) {
        return new MarketRegisterInfo(new BigDecimal(priceStep), new BigDecimal(quantityStep),
                new BigDecimal(minQuantity), maxLeverage, fundingSchedule);
    }
}
