package coin.coinzzickmock.domain.account;

import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.KoreanTime;
import coin.coinzzickmock.domain.shared.Usdt;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** 잔고가 바뀔 때마다 한 줄씩 남긴다. 고치거나 지우지 않는다. 한 계좌의 금액을 모두 더하면 현재 잔고와 같다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BalanceChange extends AbstractEntity {
    @ManyToOne
    private Account account;

    private BalanceChangeType type;
    private Usdt amount;
    private Usdt balanceAfter;

    /** 주문이 이미 계좌를 참조하므로 서로 참조하지 않게 id만 둔다. */
    private @Nullable Long orderId;

    private LocalDate date;
    private Instant occurredAt;

    /** 잔고를 바꾼 뒤에 부른다. */
    static BalanceChange record(
            Account account, BalanceChangeType type, Usdt amount, @Nullable Long orderId, Instant now) {
        BalanceChange change = new BalanceChange();
        change.account = account;
        change.type = type;
        change.amount = amount;
        change.balanceAfter = account.getBalance();
        change.orderId = orderId;
        change.date = KoreanTime.dateOf(now);
        change.occurredAt = now;

        return change;
    }
}
