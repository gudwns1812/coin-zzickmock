package coin.coinzzickmock.domain.position;

public enum CloseReason {
    /** 시장가로 직접 닫음 */
    MANUAL,
    /** 지정가로 닫음 */
    LIMIT_CLOSE,
    TAKE_PROFIT,
    STOP_LOSS,
    LIQUIDATION
}
