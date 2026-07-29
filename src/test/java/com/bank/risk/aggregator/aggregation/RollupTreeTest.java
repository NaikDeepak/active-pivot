package com.bank.risk.aggregator.aggregation;

import com.bank.risk.aggregator.model.RiskDelta;
import com.bank.risk.aggregator.model.RiskRecord;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class RollupTreeTest {

    private static final Instant AS_OF = Instant.parse("2026-07-16T17:00:00Z");

    private static RiskRecord record(String tradeId, String book, String desk, String riskFactor, double value) {
        return new RiskRecord(tradeId, book, desk, "USD", riskFactor, "5Y", 1_000_000, value, AS_OF);
    }

    @Test
    void emptyTreeSnapshotIsZeroTotalWithNoChildren() {
        RollupTree tree = new RollupTree();

        AggregateNodeDto root = tree.snapshot();

        assertThat(root.name()).isEqualTo("TOTAL");
        assertThat(root.riskMeasureSum()).isZero();
        assertThat(root.tradeCount()).isZero();
        assertThat(root.children()).isEmpty();
    }

    @Test
    void singleRecordAppearsAtEveryLevelOfItsPath() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100.5));

        AggregateNodeDto root = tree.snapshot();

        assertThat(root.riskMeasureSum()).isEqualTo(100.5);
        assertThat(root.tradeCount()).isEqualTo(1);

        AggregateNodeDto book = root.children().get(0);
        AggregateNodeDto desk = book.children().get(0);
        AggregateNodeDto riskFactor = desk.children().get(0);
        assertThat(book.name()).isEqualTo("RATES-LDN-1");
        assertThat(desk.name()).isEqualTo("RATES");
        assertThat(riskFactor.name()).isEqualTo("USD.SOFR");
        for (AggregateNodeDto node : List.of(book, desk, riskFactor)) {
            assertThat(node.riskMeasureSum()).isEqualTo(100.5);
            assertThat(node.tradeCount()).isEqualTo(1);
        }
        assertThat(riskFactor.children()).isEmpty();
    }

    @Test
    void recordsGroupCorrectlyAcrossSharedAndDistinctPaths() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100));
        tree.apply(record("T-2", "RATES-LDN-1", "RATES", "USD.SOFR", 50));
        tree.apply(record("T-3", "RATES-LDN-1", "RATES", "USD.LIBOR", 25));
        tree.apply(record("T-4", "FX-LDN-1", "FX", "EURUSD", -30));

        AggregateNodeDto root = tree.snapshot();

        assertThat(root.riskMeasureSum()).isEqualTo(145);
        assertThat(root.tradeCount()).isEqualTo(4);
        // children sorted by name: FX-LDN-1, RATES-LDN-1
        assertThat(root.children()).extracting(AggregateNodeDto::name)
                .containsExactly("FX-LDN-1", "RATES-LDN-1");

        AggregateNodeDto ratesBook = root.children().get(1);
        assertThat(ratesBook.riskMeasureSum()).isEqualTo(175);
        assertThat(ratesBook.tradeCount()).isEqualTo(3);

        AggregateNodeDto ratesDesk = ratesBook.children().get(0);
        assertThat(ratesDesk.children()).extracting(AggregateNodeDto::name)
                .containsExactly("USD.LIBOR", "USD.SOFR");
        assertThat(ratesDesk.children().get(1).riskMeasureSum()).isEqualTo(150);
        assertThat(ratesDesk.children().get(1).tradeCount()).isEqualTo(2);
    }

    @Test
    void reAggregationAfterUpdateOnlyChangesAffectedPathValues() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100));
        tree.apply(record("T-2", "FX-LDN-1", "FX", "EURUSD", 40));

        tree.apply(record("T-3", "RATES-LDN-1", "RATES", "USD.SOFR", -20.25));
        AggregateNodeDto root = tree.snapshot();

        assertThat(root.riskMeasureSum()).isCloseTo(119.75, within(1e-9));
        AggregateNodeDto ratesBook = root.children().get(1);
        assertThat(ratesBook.riskMeasureSum()).isCloseTo(79.75, within(1e-9));
        // untouched branch unchanged
        AggregateNodeDto fxBook = root.children().get(0);
        assertThat(fxBook.riskMeasureSum()).isEqualTo(40);
        assertThat(fxBook.tradeCount()).isEqualTo(1);
    }

    @Test
    void snapshotIsImmutablePointInTimeCopy() {
        RollupTree tree = new RollupTree();
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100));

        AggregateNodeDto before = tree.snapshot();
        tree.apply(record("T-2", "RATES-LDN-1", "RATES", "USD.SOFR", 50));

        assertThat(before.riskMeasureSum()).isEqualTo(100);
        assertThat(tree.snapshot().riskMeasureSum()).isEqualTo(150);
        assertThatThrownBy(() -> before.children().add(null))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void customHierarchyIsRespected() {
        RollupTree tree = new RollupTree(List.of(Dimension.CURRENCY, Dimension.TENOR));
        tree.apply(record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 10));

        AggregateNodeDto root = tree.snapshot();

        assertThat(root.children().get(0).name()).isEqualTo("USD");
        assertThat(root.children().get(0).children().get(0).name()).isEqualTo("5Y");
    }

    @Test
    void emptyHierarchyIsRejected() {
        assertThatThrownBy(() -> new RollupTree(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconfigureReplaysRecordsAndDeltasUnderNewHierarchy() {
        RollupTree tree = new RollupTree();
        RiskRecord r1 = record("T-1", "RATES-LDN-1", "RATES", "USD.SOFR", 100);
        RiskRecord r2 = record("T-2", "FX-LDN-1", "FX", "EURUSD", 40);
        tree.apply(r1);
        tree.apply(r2);
        RiskDelta delta = new RiskDelta("T-1", "RATES-LDN-1", "RATES", "USD", "USD.SOFR", "5Y", 25, AS_OF);
        tree.applyDelta(delta);

        tree.reconfigure(List.of(Dimension.CURRENCY, Dimension.TENOR), List.of(r1, r2), List.of(delta));

        assertThat(tree.hierarchy()).containsExactly(Dimension.CURRENCY, Dimension.TENOR);
        AggregateNodeDto root = tree.snapshot();
        assertThat(root.riskMeasureSum()).isCloseTo(165, within(1e-9));
        assertThat(root.children()).extracting(AggregateNodeDto::name).containsExactly("USD");
        AggregateNodeDto usd = root.children().get(0);
        assertThat(usd.riskMeasureSum()).isCloseTo(165, within(1e-9));
        assertThat(usd.children()).extracting(AggregateNodeDto::name).containsExactly("5Y");
    }

    @Test
    void reconfigureRejectsEmptyHierarchy() {
        RollupTree tree = new RollupTree();
        assertThatThrownBy(() -> tree.reconfigure(List.of(), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
