package coin.coinzzickmock.domain.position;

import coin.coinzzickmock.domain.account.MarginMode;
import coin.coinzzickmock.domain.market.CoinPrice;
import coin.coinzzickmock.domain.market.Market;
import coin.coinzzickmock.domain.shared.Usdt;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** 한 계좌에서 청산할 포지션을 고른다. 한 번에 하나만 고르므로, 닫은 뒤 바뀐 잔고로 다시 판정한다. */
public class LiquidationPolicy {
    /**
     * 격리를 먼저 본다. 격리를 닫으면 남은 증거금이 잔고로 돌아와 교차가 버틸 수도 있다.
     *
     * @param positions 그 계좌의 포지션 전부. 일부만 넘기면 교차의 남은 돈이 틀린다
     * @param markPrices 열린 포지션이 있는 모든 시장의 평가 가격
     */
    public Optional<Position> findTarget(
            Usdt balance, Collection<Position> positions, Map<Market, CoinPrice> markPrices) {
        List<Risk> risks = positions.stream()
                .filter(Position::isOpen)
                .map(position -> Risk.of(position, markPrices))
                .toList();
        List<Risk> isolated = risks.stream().filter(Risk::isIsolated).toList();
        List<Risk> cross = risks.stream().filter(risk -> !risk.isIsolated()).toList();

        List<Risk> isolatedTargets = isolated.stream().filter(Risk::isBelowMaintenance).toList();
        if (!isolatedTargets.isEmpty()) {
            return mostDangerous(isolatedTargets);
        }

        return isCrossBelowMaintenance(balance, isolated, cross) ? mostDangerous(cross) : Optional.empty();
    }

    private static boolean isCrossBelowMaintenance(Usdt balance, List<Risk> isolated, List<Risk> cross) {
        Usdt remaining = balance.minus(sum(isolated, Risk::margin)).plus(sum(cross, Risk::unrealizedPnl));

        return remaining.compareTo(sum(cross, Risk::maintenanceMargin)) < 0;
    }

    private static Optional<Position> mostDangerous(List<Risk> risks) {
        return risks.stream()
                .min(Comparator.comparing(Risk::safety))
                .map(Risk::position);
    }

    private static Usdt sum(List<Risk> risks, Function<Risk, Usdt> amount) {
        return risks.stream().map(amount).reduce(Usdt.ZERO, Usdt::plus);
    }

    private record Risk(Position position, CoinPrice markPrice) {
        static Risk of(Position position, Map<Market, CoinPrice> markPrices) {
            CoinPrice markPrice = Objects.requireNonNull(markPrices.get(position.getMarket()), "평가 가격이 없습니다");

            return new Risk(position, markPrice);
        }

        Usdt margin() {
            return position.margin();
        }

        Usdt unrealizedPnl() {
            return position.unrealizedPnl(markPrice);
        }

        Usdt maintenanceMargin() {
            return position.maintenanceMargin(markPrice);
        }

        boolean isIsolated() {
            return position.getMarginMode() == MarginMode.ISOLATED;
        }

        boolean isBelowMaintenance() {
            return position.isBelowMaintenance(markPrice);
        }

        /** 작을수록 위험하다. */
        BigDecimal safety() {
            Usdt remaining = margin().plus(unrealizedPnl());

            return remaining.amount().divide(maintenanceMargin().amount(), MathContext.DECIMAL128);
        }
    }
}
