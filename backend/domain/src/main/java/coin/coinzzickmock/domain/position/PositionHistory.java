package coin.coinzzickmock.domain.position;

import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Entity;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** 차트에는 보이지 않고 포지션 히스토리에 들어가야 보이는 값. 포지션을 열 때 만들고 거래할 때마다 쌓는다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PositionHistory extends AbstractEntity {
    private Instant openedAt;

    private Usdt openFee;
    private Usdt closeFee;
    private Usdt fundingCost;

    /** 닫은 가격 x 수량의 합계. 평균 종료가를 계산할 때 쓴다. */
    private Usdt closedValue;

    /** 완전히 닫히기 전에는 없다. */
    private @Nullable CloseResult closeResult;

    static PositionHistory start(Usdt openFee, Instant now) {
        PositionHistory history = new PositionHistory();
        history.openedAt = Objects.requireNonNull(now);
        history.openFee = openFee;
        history.closeFee = Usdt.ZERO;
        history.fundingCost = Usdt.ZERO;
        history.closedValue = Usdt.ZERO;

        return history;
    }

    void addOpen(Usdt fee) {
        this.openFee = openFee.plus(fee);
    }

    void addClose(CoinPrice price, CoinQuantity quantity, Usdt fee) {
        this.closedValue = closedValue.plus(price.multiply(quantity));
        this.closeFee = closeFee.plus(fee);
    }

    /** @param margin 지금까지 닫은 전체 수량의 증거금. 수익률의 기준이다 */
    void finish(Usdt realizedPnl, CoinQuantity closedQuantity, Usdt margin, CloseReason reason, Instant now) {
        Usdt netPnl = realizedPnl.minus(openFee).minus(closeFee).minus(fundingCost);

        this.closeResult = new CloseResult(
                now,
                CoinPrice.average(closedValue, closedQuantity),
                netPnl,
                netPnl.ratioTo(margin),
                reason);
    }
}
