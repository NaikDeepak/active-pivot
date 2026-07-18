package com.bank.risk.aggregator.aggregation;

import com.bank.risk.aggregator.model.RiskDelta;
import com.bank.risk.aggregator.model.RiskRecord;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RollupTreeDeltaTest {

    private static final Instant AS_OF = Instant.parse("2026-07-17T10:00:00Z");

    private static RiskRecord record(String tradeId, String book, String desk, String riskFactor, double value) {
        return new RiskRecord(tradeId, book, desk, "USD", riskFactor, "5Y", 1_000_000, value, AS_OF);
    }

    private static RiskDelta delta(String book, String desk, String riskFactor, double measureDelta) {
        return new RiskDelta("T-1", book, desk, "USD", riskFactor, "5Y", measureDelta, AS_OF);
    }

    @Test
    void deltaChangesOnlyTouchedNodesAndLeavesOtherBranchesIdentical() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100));
        tree.apply(record("T-2", "RATES-LDN-1", "RATES", "USD.LIBOR", 60));
        tree.apply(record("T-3", "FX-LDN-1", "FX", "EURUSD", 40));
        AggregateNodeDto before = tree.snapshot();

        tree.applyDelta(delta("RATES-LDN-1", "RATES", "USD.SOFR", 25));
        AggregateNodeDto after = tree.snapshot();

        // untouched branch: deep-equal to before (records give structural equality)
        AggregateNodeDto fxBefore = childByName(before, "FX-LDN-1");
        AggregateNodeDto fxAfter = childByName(after, "FX-LDN-1");
        assertThat(fxAfter).isEqualTo(fxBefore);

        // untouched sibling leaf under the touched desk: unchanged
        AggregateNodeDto ratesDeskAfter = childByName(childByName(after, "RATES-LDN-1"), "RATES");
        assertThat(childByName(ratesDeskAfter, "USD.LIBOR").riskMeasureSum()).isEqualTo(60);

        // touched path: every level moved by exactly the delta, counts untouched
        assertThat(after.riskMeasureSum()).isEqualTo(225);
        assertThat(after.tradeCount()).isEqualTo(3);
        AggregateNodeDto bookAfter = childByName(after, "RATES-LDN-1");
        assertThat(bookAfter.riskMeasureSum()).isEqualTo(185);
        assertThat(bookAfter.tradeCount()).isEqualTo(2);
        assertThat(childByName(ratesDeskAfter, "USD.SOFR").riskMeasureSum()).isEqualTo(125);
    }

    @Test
    void applyDeltaReturnsExactlyTheTouchedCellsWithNewValues() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100));

        List<AggregateCellUpdate> touched = tree.applyDelta(delta("RATES-LDN-1", "RATES", "USD.SOFR", -30));

        assertThat(touched).containsExactly(
                new AggregateCellUpdate(List.of(), 70, 1),
                new AggregateCellUpdate(List.of("RATES-LDN-1"), 70, 1),
                new AggregateCellUpdate(List.of("RATES-LDN-1", "RATES"), 70, 1),
                new AggregateCellUpdate(List.of("RATES-LDN-1", "RATES", "USD.SOFR"), 70, 1));
    }

    @Test
    void deltaOnUnseenPathCreatesBranchWithZeroTradeCount() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100));

        tree.applyDelta(delta("CREDIT-NY-1", "CREDIT", "CDX.IG", 15));
        AggregateNodeDto after = tree.snapshot();

        assertThat(after.riskMeasureSum()).isEqualTo(115);
        assertThat(after.tradeCount()).isEqualTo(1);
        AggregateNodeDto credit = childByName(after, "CREDIT-NY-1");
        assertThat(credit.riskMeasureSum()).isEqualTo(15);
        assertThat(credit.tradeCount()).isZero();
    }

    private static AggregateNodeDto childByName(AggregateNodeDto parent, String name) {
        return parent.children().stream()
                .filter(c -> c.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no child named " + name + " under " + parent.name()));
    }
}
