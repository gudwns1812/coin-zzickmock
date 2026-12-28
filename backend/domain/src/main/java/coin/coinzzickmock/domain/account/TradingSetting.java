package coin.coinzzickmock.domain.account;

import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 시장마다 하나씩 둔다. 그 시장의 모든 주문과 포지션이 이 설정을 따른다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TradingSetting extends AbstractEntity {
    private static final int DEFAULT_LEVERAGE = 10;

    @ManyToOne
    private Market market;

    private MarginMode marginMode;
    private int leverage;

    static TradingSetting defaultOf(Market market) {
        TradingSetting setting = new TradingSetting();
        setting.market = market;
        setting.marginMode = MarginMode.CROSS;
        setting.leverage = Math.min(DEFAULT_LEVERAGE, market.getMaxLeverage());

        return setting;
    }

    void changeMarginMode(MarginMode marginMode) {
        this.marginMode = Objects.requireNonNull(marginMode);
    }

    void changeLeverage(int leverage) {
        market.validateLeverage(leverage);

        this.leverage = leverage;
    }
}
