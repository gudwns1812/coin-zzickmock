package coin.coinzzickmock.domain.account;

import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.shared.AbstractEntity;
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
    public static final BigDecimal INITIAL_BALANCE = new BigDecimal("100000");
    private static final int MAX_AMOUNT_SCALE = 8;

    @OneToOne
    private Member member;
    private BigDecimal balance;
    private BigDecimal positionMargin;
    private BigDecimal orderMargin;

    @OneToOne
    @Getter(AccessLevel.NONE)
    private Refill refill;

    @OneToMany
    @Getter(AccessLevel.NONE)
    private List<TradingSetting> tradingSettings = new ArrayList<>();

    public static OpenedAccount open(Member member, Instant now) {
        Account account = new Account();
        account.member = Objects.requireNonNull(member);
        account.balance = BigDecimal.ZERO;
        account.positionMargin = BigDecimal.ZERO;
        account.orderMargin = BigDecimal.ZERO;
        account.refill = Refill.startingAt(now);
        BalanceChange signUp = account.changeBalance(BalanceChangeType.SIGN_UP, INITIAL_BALANCE, null, now).orElseThrow();
        return new OpenedAccount(account, signUp);
    }

    /** 손실이 난 직후에는 묶인 돈보다 잔고가 적어 음수일 수 있다. 이때 주문 서비스가 대기 주문을 취소한다. */
    public BigDecimal availableBalance() {
        return balance.subtract(positionMargin).subtract(orderMargin);
    }

    public void reserveForOrder(BigDecimal amount) {
        requirePositive(amount);
        requireAvailable(amount);
        this.orderMargin = orderMargin.add(amount);
    }

    public void releaseOrder(BigDecimal amount) {
        requirePositive(amount);
        Assert.state(amount.compareTo(orderMargin) <= 0, "주문에 묶인 돈보다 많이 풀 수 없습니다");
        this.orderMargin = orderMargin.subtract(amount);
    }

    public List<BalanceChange> applyOpen(BigDecimal margin, BigDecimal fee, long orderId, Instant now) {
        requirePositive(margin);
        requireNotNegative(fee);
        requireAvailable(margin.add(fee));
        this.positionMargin = positionMargin.add(margin);
        return changeBalance(BalanceChangeType.FEE, fee.negate(), orderId, now).stream().toList();
    }

    /** 직접 닫기, 익절/손절, 청산에 모두 쓴다. 잔고보다 많이 잃으면 잔고까지만 빼고, 내역에도 실제로 뺀 금액을 남긴다. */
    public List<BalanceChange> applyClose(
            BigDecimal pnl, BigDecimal margin, BigDecimal fee, long orderId, Instant now) {
        requireStorable(pnl);
        requirePositive(margin);
        requireNotNegative(fee);
        Assert.state(margin.compareTo(positionMargin) <= 0, "포지션에 쓴 증거금보다 많이 돌려받을 수 없습니다");
        this.positionMargin = positionMargin.subtract(margin);
        Optional<BalanceChange> pnlChange = changeBalance(BalanceChangeType.PNL, pnl, orderId, now);
        Optional<BalanceChange> feeChange = changeBalance(BalanceChangeType.FEE, fee.negate(), orderId, now);
        return Stream.of(pnlChange, feeChange).flatMap(Optional::stream).toList();
    }

    public BalanceChange refill(Instant now) {
        Assert.state(positionMargin.signum() == 0 && orderMargin.signum() == 0, "열린 포지션과 대기 주문이 없어야 리필할 수 있습니다");
        Assert.state(balance.compareTo(INITIAL_BALANCE) < 0, "잔고가 100,000 USDT보다 적을 때만 리필할 수 있습니다");
        refill.use(now);
        return changeBalance(BalanceChangeType.REFILL, INITIAL_BALANCE.subtract(balance), null, now).orElseThrow();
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

    /** 대기 주문이 있어 바꿀 수 없는지는 계좌 밖에서 먼저 확인한다. */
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
        return tradingSettings.stream().filter(setting -> setting.getMarket().equals(market)).findFirst();
    }

    /** 잔고는 0 아래로 내려가지 않는다. 바뀐 금액이 없으면 내역도 없다. */
    private Optional<BalanceChange> changeBalance(
            BalanceChangeType type, BigDecimal requested, @Nullable Long orderId, Instant now) {
        BigDecimal amount = requested.max(balance.negate());
        if (amount.signum() == 0) {
            return Optional.empty();
        }
        this.balance = balance.add(amount);
        return Optional.of(BalanceChange.record(this, type, amount, orderId, now));
    }

    private void requireAvailable(BigDecimal amount) {
        if (amount.compareTo(availableBalance()) > 0) {
            throw new InsufficientBalanceException();
        }
    }

    private static void requirePositive(BigDecimal amount) {
        requireStorable(amount);
        Assert.isTrue(amount.signum() > 0, "금액은 0보다 커야 합니다");
    }

    private static void requireNotNegative(BigDecimal amount) {
        requireStorable(amount);
        Assert.isTrue(amount.signum() >= 0, "금액은 음수일 수 없습니다");
    }

    /** 저장하면서 반올림되면 내역의 합과 잔고가 어긋난다. */
    private static void requireStorable(BigDecimal amount) {
        Assert.isTrue(amount.stripTrailingZeros().scale() <= MAX_AMOUNT_SCALE, "금액은 소수 8자리까지 쓸 수 있습니다");
    }
}
