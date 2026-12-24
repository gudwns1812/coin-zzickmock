package coin.coinzzickmock.domain.position;

import coin.coinzzickmock.domain.shared.Usdt;

/** 포지션을 닫아 계좌에 반영할 금액. pnl은 확정된 손익, margin은 돌려줄 증거금이다. */
public record CloseSettlement(Usdt pnl, Usdt margin) {
}
