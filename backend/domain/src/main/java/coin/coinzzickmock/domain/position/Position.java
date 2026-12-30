package coin.coinzzickmock.domain.position;

import coin.coinzzickmock.domain.account.Account;
import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.account.TradingSetting;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.CoinQuantity;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.util.Assert;

/**
 * 지금 들고 있는 상태와 차트에 보이는 값을 가진다. 히스토리에서만 보이는 값은 PositionHistory에 둔다.
 * 계좌를 바꾸지 않고, 계좌에 반영할 금액을 돌려준다. 부르는 쪽은 같은 트랜잭션에서 계좌에 반영해야 한다.
 * 증거금은 언제나 margin()의 차이로 돌려주므로, 계좌의 증거금은 열린 포지션의 margin()을 모두 더한 값과 같다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Position extends AbstractEntity {
    private static final BigDecimal MAINTENANCE_MARGIN_RATE = new BigDecimal("0.005");

    @ManyToOne
    private Account account;

    @ManyToOne
    private Market market;

    private PositionSide side;
    private MarginMode marginMode;
    private int leverage;
    private PositionStatus status;

    private CoinQuantity quantity;
    private CoinPrice entryPrice;

    private CoinQuantity closedQuantity;
    private Usdt realizedPnl;

    @OneToOne
    private PositionHistory history;

    /** 레버리지와 마진 모드는 계좌의 거래 설정을 따른다. 쓸 증거금은 margin()이다. */
    public static Position open(
            Account account,
            Market market,
            PositionSide side,
            CoinQuantity quantity,
            CoinPrice price,
            Usdt fee,
            Instant now) {
        market.validateQuantity(quantity);
        fee.requireNotNegative();

        TradingSetting setting = account.tradingSettingOf(market);

        Position position = new Position();
        position.account = account;
        position.market = market;
        position.side = Objects.requireNonNull(side);
        position.marginMode = setting.getMarginMode();
        position.leverage = setting.getLeverage();
        position.status = PositionStatus.OPEN;
        position.quantity = quantity;
        position.entryPrice = Objects.requireNonNull(price);
        position.closedQuantity = CoinQuantity.ZERO;
        position.realizedPnl = Usdt.ZERO;
        position.history = PositionHistory.start(fee, now);

        return position;
    }

    /** 더 쓴 증거금을 돌려준다. 대기 주문이 묶어 둔 돈을 넘지 않도록 진입가를 버림한다. */
    public Usdt increase(CoinQuantity quantity, CoinPrice price, Usdt fee) {
        requireOpen();
        market.validateQuantity(quantity);
        fee.requireNotNegative();

        Usdt before = margin();
        CoinQuantity total = this.quantity.plus(quantity);
        Usdt value = entryPrice.multiply(this.quantity).plus(price.multiply(quantity));

        this.entryPrice = CoinPrice.averageDown(value, total);
        this.quantity = total;
        history.addOpen(fee);

        return margin().minus(before);
    }

    /** 이 수량을 이 가격에 닫으면 확정될 손익. 격리는 돌려받을 증거금보다 많이 잃지 않는다. */
    public Usdt closingPnl(CoinQuantity quantity, CoinPrice price) {
        requireClosable(quantity);

        return limitLoss(pnlOf(quantity, price), returnedMarginOf(quantity));
    }

    /** 직접 닫기, 익절/손절, 청산에 모두 쓴다. 남은 수량이 최소 주문 수량보다 적어도 닫을 수 있다. */
    public CloseSettlement reduce(
            CoinQuantity quantity, CoinPrice price, Usdt fee, CloseReason reason, Instant now) {
        fee.requireNotNegative();
        Objects.requireNonNull(reason);
        Objects.requireNonNull(now);

        Usdt pnl = closingPnl(quantity, price);
        Usdt returnedMargin = returnedMarginOf(quantity);

        this.quantity = this.quantity.minus(quantity);
        this.closedQuantity = closedQuantity.plus(quantity);
        this.realizedPnl = realizedPnl.plus(pnl);
        history.addClose(price, quantity, fee);

        if (this.quantity.isZero()) {
            close(reason, now);
        }

        return new CloseSettlement(pnl, returnedMargin);
    }

    /**
     * 증거금이 얼마나 달라졌는지 돌려준다. 레버리지를 낮추면 플러스, 높이면 마이너스이다.
     * 격리는 증거금이 줄어 바로 청산될 만큼 높일 수 없다. 낮추면 청산에서 멀어지므로 언제나 할 수 있다.
     */
    public Usdt changeLeverage(int leverage, CoinPrice markPrice) {
        requireOpen();
        market.validateLeverage(leverage);

        Usdt before = margin();
        Usdt after = marginOf(quantity, leverage);

        Assert.state(marginMode == MarginMode.CROSS || leverage <= this.leverage
                || !isBelowMaintenance(after, markPrice), "레버리지를 높이면 바로 청산되어 바꿀 수 없습니다");

        this.leverage = leverage;

        return after.minus(before);
    }

    /** 맡긴 돈이 필요한 돈보다 적어지지 않게 올림한다. */
    public static Usdt requiredMargin(CoinPrice price, CoinQuantity quantity, int leverage) {
        return price.multiply(quantity).divideUp(leverage);
    }

    public Usdt margin() {
        return marginOf(quantity, leverage);
    }

    public Usdt unrealizedPnl(CoinPrice markPrice) {
        return pnlOf(quantity, markPrice);
    }

    public Usdt maintenanceMargin(CoinPrice markPrice) {
        return markPrice.multiply(quantity).multiply(MAINTENANCE_MARGIN_RATE);
    }

    /** 격리일 때 청산해야 하는지. 교차는 포지션 하나만 보고 알 수 없다. */
    boolean isBelowMaintenance(CoinPrice markPrice) {
        return isBelowMaintenance(margin(), markPrice);
    }

    public boolean isOpen() {
        return status == PositionStatus.OPEN;
    }

    private void close(CloseReason reason, Instant now) {
        this.status = PositionStatus.CLOSED;
        history.finish(realizedPnl, closedQuantity, marginOf(closedQuantity, leverage), reason, now);
    }

    private Usdt returnedMarginOf(CoinQuantity quantity) {
        return margin().minus(marginOf(this.quantity.minus(quantity), leverage));
    }

    /** 격리는 맡긴 증거금까지만 잃는다. 교차는 잔고까지 잃을 수 있고, 그 한도는 계좌가 지킨다. */
    private Usdt limitLoss(Usdt pnl, Usdt margin) {
        return marginMode == MarginMode.ISOLATED ? pnl.max(margin.negate()) : pnl;
    }

    private Usdt marginOf(CoinQuantity quantity, int leverage) {
        return requiredMargin(entryPrice, quantity, leverage);
    }

    private Usdt pnlOf(CoinQuantity quantity, CoinPrice price) {
        return side.profitPerUnit(entryPrice, price).multiply(quantity.value());
    }

    private boolean isBelowMaintenance(Usdt margin, CoinPrice markPrice) {
        return margin.plus(unrealizedPnl(markPrice)).compareTo(maintenanceMargin(markPrice)) < 0;
    }

    private void requireOpen() {
        Assert.state(isOpen(), "이미 닫힌 포지션입니다");
    }

    public void requireClosable(CoinQuantity quantity) {
        requireOpen();
        Assert.isTrue(!quantity.isZero(), "수량은 0보다 커야 합니다");
        Assert.isTrue(quantity.compareTo(this.quantity) <= 0, "가진 수량보다 많이 닫을 수 없습니다");
        Assert.isTrue(market.isMultipleOfQuantityStep(quantity), "수량이 시장의 수량 단위에 맞지 않습니다");
    }
}
