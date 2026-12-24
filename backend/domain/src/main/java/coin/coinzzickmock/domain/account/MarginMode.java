package coin.coinzzickmock.domain.account;

public enum MarginMode {
    /** 그 포지션에 맡긴 증거금까지만 잃는다. */
    ISOLATED,
    /** 계좌 잔고까지 써서 버틴다. */
    CROSS
}
