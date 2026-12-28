package coin.coinzzickmock.domain.account;

import static coin.coinzzickmock.domain.account.AccountFixture.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import coin.coinzzickmock.domain.member.MemberFixture;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.state.Action;
import net.jqwik.api.state.ActionChain;
import net.jqwik.api.state.Transformer;

class AccountPropertyTest {
    /** 주문, 열기, 닫기, 리필을 어떤 순서로 해도 성립해야 한다. */
    @Property
    void 내역을_모두_더하면_언제나_잔고와_같다(@ForAll("trades") ActionChain<Ledger> chain) {
        chain.withInvariant("내역과 잔고", Ledger::assertConsistent).run();
    }

    @Provide
    Arbitrary<ActionChain<Ledger>> trades() {
        return ActionChain.startWith(Ledger::new)
                .withAction(action("묶기", (ledger, ratio, fee) -> ledger.reserve(ratio)))
                .withAction(action("풀기", (ledger, ratio, fee) -> ledger.release(ratio)))
                .withAction(3, action("열기", Ledger::open))
                .withAction(3, action("닫기", Ledger::close))
                .withAction(action("리필", (ledger, ratio, fee) -> ledger.closeAllAndRefillNextWeek(fee)))
                .withMaxTransformations(30);
    }

    private static Action.Independent<Ledger> action(String name, Step step) {
        return () -> Combinators.combine(percent(), Arbitraries.integers().between(0, 300))
                .as((ratio, fee) -> Transformer.mutate(name + " " + ratio + "% " + fee, ledger ->
                        step.run(ledger, ratio, new Usdt(new BigDecimal(fee).movePointLeft(2)))));
    }

    private static Arbitrary<Integer> percent() {
        return Arbitraries.integers().between(1, 100);
    }

    private interface Step {
        void run(Ledger ledger, int ratio, Usdt fee);
    }

    private static final class Ledger {
        private final Account account;
        private final List<BalanceChange> changes = new ArrayList<>();
        private Instant now = WEDNESDAY;

        Ledger() {
            OpenedAccount opened = Account.open(MemberFixture.passwordMember(), WEDNESDAY);
            account = opened.account();
            changes.add(opened.signUp());
        }

        void reserve(int ratio) {
            Usdt amount = part(account.availableBalance(), ratio);
            if (amount.isPositive()) {
                account.reserveForOrder(amount);
            }
        }

        void release(int ratio) {
            Usdt amount = part(account.getOrderMargin(), ratio);
            if (amount.isPositive()) {
                account.releaseOrder(amount);
            }
        }

        void open(int ratio, Usdt fee) {
            Usdt margin = part(account.availableBalance().minus(fee), ratio);
            if (margin.isPositive()) {
                changes.addAll(account.applyOpen(MarginMode.CROSS, margin, fee, 1L, now));
            }
        }

        /** 증거금의 3배 손실부터 3배 이익까지 만들어 잔고보다 많이 잃는 경우도 나온다. */
        void close(int ratio, Usdt fee) {
            Usdt margin = part(account.getPositionMargin(), ratio);
            if (margin.isPositive()) {
                Usdt pnl = part(margin, (int) (fee.amount().doubleValue() * 200) - 300);
                changes.addAll(account.applyClose(MarginMode.CROSS, pnl, margin, fee, 1L, now));
            }
        }

        void closeAllAndRefillNextWeek(Usdt fee) {
            now = now.plus(Duration.ofDays(7));
            release(100);
            close(100, fee);
            if (account.getBalance().compareTo(Account.INITIAL_BALANCE) < 0) {
                changes.add(account.refill(now));
            }
        }

        void assertConsistent() {
            Usdt sum = Usdt.ZERO;
            for (BalanceChange change : changes) {
                sum = sum.plus(change.getAmount());
                assertThat(change.getAmount()).isNotEqualTo(Usdt.ZERO);
                assertThat(change.getBalanceAfter()).isEqualTo(sum).isGreaterThanOrEqualTo(Usdt.ZERO);
            }
            assertThat(account.getBalance()).isEqualTo(sum);
            assertThat(account.getPositionMargin()).isGreaterThanOrEqualTo(Usdt.ZERO);
            assertThat(account.getOrderMargin()).isGreaterThanOrEqualTo(Usdt.ZERO);
        }

        private static Usdt part(Usdt amount, int ratio) {
            return new Usdt(amount.amount().multiply(BigDecimal.valueOf(ratio)).movePointLeft(2)
                    .setScale(8, RoundingMode.DOWN));
        }
    }
}
