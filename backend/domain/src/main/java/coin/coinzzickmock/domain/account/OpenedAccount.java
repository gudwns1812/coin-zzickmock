package coin.coinzzickmock.domain.account;

/** 새 계좌와, 그 계좌가 가입하면서 받은 돈의 내역. 둘을 함께 저장한다. */
public record OpenedAccount(Account account, BalanceChange signUp) {
}
