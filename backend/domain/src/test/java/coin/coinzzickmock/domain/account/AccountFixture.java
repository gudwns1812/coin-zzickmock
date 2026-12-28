package coin.coinzzickmock.domain.account;

import coin.coinzzickmock.domain.member.MemberFixture;
import java.time.Instant;

public final class AccountFixture {
    /** 한국 시각 2026-01-07 수요일 정오 */
    public static final Instant WEDNESDAY = Instant.parse("2026-01-07T12:00:00+09:00");

    private AccountFixture() {
    }

    public static Account account() {
        return Account.open(MemberFixture.passwordMember(), WEDNESDAY).account();
    }
}
