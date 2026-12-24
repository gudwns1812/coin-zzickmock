package coin.coinzzickmock.domain.account;

public class InsufficientBalanceException extends RuntimeException {
    public InsufficientBalanceException() {
        super("사용 가능 금액이 부족합니다");
    }
}
