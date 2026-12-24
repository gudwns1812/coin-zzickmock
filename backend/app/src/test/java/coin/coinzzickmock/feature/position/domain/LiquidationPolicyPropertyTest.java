package coin.coinzzickmock.feature.position.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import coin.coinzzickmock.common.trading.LiquidationFormula;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleFunction;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/** 근거: docs/product-specs/coin-futures-simulation-rules.md "청산 규칙". */
class LiquidationPolicyPropertyTest {
    private static final String TARGET = "BTCUSDT";

    private final LiquidationPolicy liquidationPolicy = new LiquidationPolicy();

    @Property
    void crossAccountCrossesIntoLiquidationExactlyAtEstimatedPrice(
            @ForAll("targetCrossPositions") List<PositionSnapshot> targets,
            @ForAll("otherCrossPositions") List<PositionSnapshot> others,
            @ForAll("isolatedPositions") List<PositionSnapshot> isolated,
            @ForAll @IntRange(max = 1_000_000) int walletBalance
    ) {
        CrossLiquidationEstimate estimate = liquidationPolicy.estimateCrossLiquidationPrice(
                walletBalance, concat(targets, others, isolated), TARGET);
        DoubleFunction<CrossLiquidationAssessment> assessAt = targetMarkPrice -> liquidationPolicy.assessCross(
                walletBalance,
                concat(targets.stream().map(it -> it.markToMarket(targetMarkPrice)).toList(), others, isolated)
        );

        if (estimate.liquidationPrice() == null) {
            // 양수 청산가가 없다면 가격이 0 근처든 매우 크든 판정이 같아야 한다.
            assertThat(estimate.liquidationPriceType()).isEqualTo(CrossLiquidationEstimate.TYPE_UNAVAILABLE);
            assertThat(assessAt.apply(1e-6).breached()).isEqualTo(assessAt.apply(1e12).breached());
            return;
        }

        double price = estimate.liquidationPrice();
        CrossLiquidationAssessment atBoundary = assessAt.apply(price);
        assertThat(atBoundary.crossEquity()).isCloseTo(atBoundary.maintenanceRequirement(), within(1e-3));
        assertThat(assessAt.apply(price * 0.99).breached())
                .isNotEqualTo(assessAt.apply(price * 1.01).breached());
        assertThat(estimate.liquidationPriceType()).isEqualTo(
                others.isEmpty() ? CrossLiquidationEstimate.TYPE_EXACT : CrossLiquidationEstimate.TYPE_ESTIMATED
        );
    }

    @Property
    void ranksCrossPositionsByRiskRatioThenLossThenStableKey(
            @ForAll("tieProneCrossPositions") List<PositionSnapshot> positions
    ) {
        List<String> expected = positions.stream()
                .sorted(Comparator.comparingDouble(LiquidationPolicyPropertyTest::specRiskRatio)
                        .thenComparing(it -> -Math.max(0, -it.unrealizedPnl(it.markPrice())))
                        .thenComparing(LiquidationPolicyPropertyTest::specStableKey))
                .map(LiquidationPolicyPropertyTest::specStableKey)
                .toList();

        assertThat(liquidationPolicy.assessCross(1_000, positions).rankedRisks())
                .extracting(risk -> specStableKey(risk.position()))
                .containsExactlyElementsOf(expected);
    }

    @Property
    void isolatedPositionIsBreachedExactlyBeyondItsLiquidationPrice(
            @ForAll("isolatedPositionsWithLiquidationPrice") PositionSnapshot position,
            @ForAll @IntRange(min = 1, max = 500) int distanceBps
    ) {
        boolean isLong = position.identity().isLong();
        double liquidationPrice = LiquidationFormula.isolatedLiquidationPrice(
                position.positionSide(), position.leverage(), position.entryPrice());
        double distance = liquidationPrice * distanceBps / 10_000d;

        assertThat(liquidationPolicy.assessIsolated(position, liquidationPrice - distance).breached())
                .isEqualTo(isLong);
        assertThat(liquidationPolicy.assessIsolated(position, liquidationPrice + distance).breached())
                .isEqualTo(!isLong);
    }

    @Provide
    Arbitrary<List<PositionSnapshot>> targetCrossPositions() {
        return position(Arbitraries.just(TARGET), "CROSS", quantities(), prices()).list().ofMinSize(1).ofMaxSize(3);
    }

    @Provide
    Arbitrary<List<PositionSnapshot>> otherCrossPositions() {
        return position(Arbitraries.just("ETHUSDT"), "CROSS", quantities(), prices()).list().ofMaxSize(3);
    }

    @Provide
    Arbitrary<List<PositionSnapshot>> isolatedPositions() {
        return position(Arbitraries.just("XRPUSDT"), "ISOLATED", quantities(), prices()).list().ofMaxSize(3);
    }

    /** 위험도와 손실이 같은 포지션이 자주 나오도록 수량과 가격의 가짓수를 줄인다. */
    @Provide
    Arbitrary<List<PositionSnapshot>> tieProneCrossPositions() {
        return position(Arbitraries.of("COIN0", "COIN1", "COIN2"), "CROSS", Arbitraries.of(1d, 2d), Arbitraries.of(90, 100, 110))
                .list().ofMaxSize(6);
    }

    /** LONG 1배는 청산가가 0이라 양옆 가격이 없다. */
    @Provide
    Arbitrary<PositionSnapshot> isolatedPositionsWithLiquidationPrice() {
        return position(Arbitraries.just(TARGET), "ISOLATED", quantities(), prices())
                .filter(position -> position.leverage() > 1 || !position.identity().isLong());
    }

    private static Arbitrary<PositionSnapshot> position(
            Arbitrary<String> symbols,
            String marginMode,
            Arbitrary<Double> quantities,
            Arbitrary<Integer> prices
    ) {
        return Combinators.combine(
                symbols, Arbitraries.of("LONG", "SHORT"), Arbitraries.integers().between(1, 50), quantities, prices, prices
        ).as((symbol, side, leverage, quantity, entryPrice, markPrice) ->
                PositionSnapshot.open(symbol, side, marginMode, leverage, quantity, entryPrice, markPrice));
    }

    private static Arbitrary<Double> quantities() {
        return Arbitraries.integers().between(1, 5_000).map(i -> i / 1_000d);
    }

    private static Arbitrary<Integer> prices() {
        return Arbitraries.integers().between(1, 100_000);
    }

    private static double specRiskRatio(PositionSnapshot position) {
        double equity = Math.max(0, position.initialMargin() + position.unrealizedPnl(position.markPrice()));
        return equity / (position.markPrice() * position.quantity() * 0.005);
    }

    private static String specStableKey(PositionSnapshot position) {
        return position.symbol() + position.positionSide() + position.marginMode();
    }

    @SafeVarargs
    private static List<PositionSnapshot> concat(List<PositionSnapshot>... groups) {
        return Arrays.stream(groups).flatMap(List::stream).toList();
    }
}
