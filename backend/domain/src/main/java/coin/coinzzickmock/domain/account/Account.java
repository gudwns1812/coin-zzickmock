package coin.coinzzickmock.domain.account;

import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 잔고를 바꾸는 메서드는 BalanceChange를 돌려준다. 부르는 쪽은 같은 트랜잭션에서 저장해야 한다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account extends AbstractEntity {
    public static final Usdt INITIAL_BALANCE = new Usdt(new BigDecimal("100000"));

    @OneToOne
    private Member member;

    private Usdt balance;
    private Usdt positionMargin;

    /** positionMargin 가운데 격리 포지션에 맡긴 돈. 다른 포지션의 손실로 잃지 않는다. */
    private Usdt isolatedMargin;

    private Usdt orderMargin;

    @OneToOne
    @Getter(AccessLevel.NONE)
    private Refill refill;

    @OneToMany
    @Getter(AccessLevel.NONE)
    private List<TradingSetting> tradingSettings = new ArrayList<>();

    public static OpenedAccount open(Member member, Instant now) {
        Account account = new Account();
        account.member = Objects.requireNonNull(member);
        account.balance = Usdt.ZERO;
        account.positionMargin = Usdt.ZERO;
        account.isolatedMargin = Usdt.ZERO;
        account.orderMargin = Usdt.ZERO;
        account.refill = Refill.startingAt(now);

        BalanceChange signUp = account
                .changeBalance(BalanceChangeType.SIGN_UP, INITIAL_BALANCE, null, now)
                .orElseThrow();

        return new OpenedAccount(account, signUp);
    }

    /** 손실이 난 직후에는 묶인 돈보다 잔고가 적어 음수일 수 있다. 이때 주문 서비스가 대기 주문을 취소한다. */
    public Usdt availableBalance() {
        return balance.minus(positionMargin).minus(orderMargin);
    }

    public void reserveForOrder(Usdt amount) {
        requirePositive(amount);
        requireAvailable(amount);

        this.orderMargin = orderMargin.plus(amount);
    }

    public void releaseOrder(Usdt amount) {
        requirePositive(amount);
        Assert.state(amount.compareTo(orderMargin) <= 0, "주문에 묶인 돈보다 많이 풀 수 없습니다");

        this.orderMargin = orderMargin.minus(amount);
    }

    public List<BalanceChange> applyOpen(
            MarginMode marginMode, Usdt margin, Usdt fee, long orderId, Instant now) {
        requirePositive(margin);
        fee.requireNotNegative();
        requireAvailable(margin.plus(fee));

        changeMargin(marginMode, margin);

        return changeBalance(BalanceChangeType.FEE, fee.negate(), orderId, now).stream().toList();
    }

    /**
     * 직접 닫기, 익절/손절, 청산에 모두 쓴다. 잔고는 남은 격리 포지션의 증거금까지만 빼고, 내역에도 실제로 뺀 금액을 남긴다.
     * 아주 조금 닫으면 돌려받을 증거금이 0일 수 있다.
     */
    public List<BalanceChange> applyClose(
            MarginMode marginMode, Usdt pnl, Usdt margin, Usdt fee, long orderId, Instant now) {
        margin.requireNotNegative();
        fee.requireNotNegative();

        changeMargin(marginMode, margin.negate());
        Optional<BalanceChange> pnlChange = changeBalance(BalanceChangeType.PNL, pnl, orderId, now);
        Optional<BalanceChange> feeChange = changeBalance(BalanceChangeType.FEE, fee.negate(), orderId, now);

        return Stream.of(pnlChange, feeChange).flatMap(Optional::stream).toList();
    }

    /** 레버리지를 바꾸면 달라진 증거금을 반영한다. 늘었으면 플러스, 줄었으면 마이너스이다. 잔고는 바뀌지 않는다. */
    public void applyMarginChange(MarginMode marginMode, Usdt difference) {
        if (difference.isPositive()) {
            requireAvailable(difference);
        }

        changeMargin(marginMode, difference);
    }

    public BalanceChange refill(Instant now) {
        Assert.state(positionMargin.isZero() && orderMargin.isZero(), "열린 포지션과 대기 주문이 없어야 리필할 수 있습니다");
        Assert.state(balance.compareTo(INITIAL_BALANCE) < 0, "잔고가 100,000 USDT보다 적을 때만 리필할 수 있습니다");

        refill.use(now);

        return changeBalance(BalanceChangeType.REFILL, INITIAL_BALANCE.minus(balance), null, now).orElseThrow();
    }

    public int remainingRefillCount(Instant now) {
        return refill.remainingCount(now);
    }

    /** 바꾼 적이 없는 시장은 기본 설정을 따른다. */
    public TradingSetting tradingSettingOf(Market market) {
        return findTradingSetting(market).orElseGet(() -> TradingSetting.defaultOf(market));
    }

    /** 대기 주문이나 열린 포지션이 있어 바꿀 수 없는지는 계좌 밖에서 먼저 확인한다. */
    public void changeMarginMode(Market market, MarginMode marginMode) {
        TradingSetting setting = tradingSettingOf(market);
        setting.changeMarginMode(marginMode);
        keep(setting);
    }

    /**
     * 대기 주문이 있어 바꿀 수 없는지는 계좌 밖에서 먼저 확인한다.
     * 그 시장에 열린 포지션이 있으면 포지션의 레버리지도 바꾸고 applyMarginChange를 함께 부른다.
     */
    public void changeLeverage(Market market, int leverage) {
        TradingSetting setting = tradingSettingOf(market);
        setting.changeLeverage(leverage);
        keep(setting);
    }

    private void keep(TradingSetting setting) {
        if (!tradingSettings.contains(setting)) {
            tradingSettings.add(setting);
        }
    }

    private Optional<TradingSetting> findTradingSetting(Market market) {
        return tradingSettings.stream()
                .filter(setting -> setting.getMarket().equals(market))
                .findFirst();
    }

    private void changeMargin(MarginMode marginMode, Usdt difference) {
        boolean isolated = Objects.requireNonNull(marginMode) == MarginMode.ISOLATED;
        Usdt used = isolated ? isolatedMargin : positionMargin.minus(isolatedMargin);
        Assert.state(!used.plus(difference).isNegative(), "포지션에 쓴 증거금보다 많이 돌려받을 수 없습니다");

        this.positionMargin = positionMargin.plus(difference);
        if (isolated) {
            this.isolatedMargin = isolatedMargin.plus(difference);
        }
    }

    /** 잔고는 격리에 맡긴 증거금 아래로 내려가지 않는다. 격리가 없으면 0까지이다. 바뀐 금액이 없으면 내역도 없다. */
    private Optional<BalanceChange> changeBalance(
            BalanceChangeType type, Usdt requested, @Nullable Long orderId, Instant now) {
        Usdt amount = requested.max(isolatedMargin.minus(balance));
        if (amount.isZero()) {
            return Optional.empty();
        }

        this.balance = balance.plus(amount);

        return Optional.of(BalanceChange.record(this, type, amount, orderId, now));
    }

    private void requireAvailable(Usdt amount) {
        if (amount.compareTo(availableBalance()) > 0) {
            throw new InsufficientBalanceException();
        }
    }

    private static void requirePositive(Usdt amount) {
        Assert.isTrue(amount.isPositive(), "금액은 0보다 커야 합니다");
    }
}
