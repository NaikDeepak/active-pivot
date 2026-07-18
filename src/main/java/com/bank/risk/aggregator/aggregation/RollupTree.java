package com.bank.risk.aggregator.aggregation;

import com.bank.risk.aggregator.model.RiskDelta;
import com.bank.risk.aggregator.model.RiskDimensions;
import com.bank.risk.aggregator.model.RiskRecord;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;

/**
 * In-memory rollup tree over a fixed dimension hierarchy (default BOOK → DESK → RISK_FACTOR).
 *
 * Concurrency model: children maps are ConcurrentHashMap and measures are
 * DoubleAdder/LongAdder, so concurrent {@link #apply} calls from Kafka consumer
 * threads are safe without locking. {@link #snapshot()} is weakly consistent —
 * it may observe a delta on a leaf before its ancestors (or vice versa) while
 * writes are in flight, which is acceptable for a live-updating trader view.
 */
@Component
public class RollupTree {

    static final String ROOT_NAME = "TOTAL";

    private final List<Dimension> hierarchy;
    private final Node root = new Node();

    public RollupTree() {
        this(List.of(Dimension.BOOK, Dimension.DESK, Dimension.RISK_FACTOR));
    }

    public RollupTree(List<Dimension> hierarchy) {
        if (hierarchy == null || hierarchy.isEmpty()) {
            throw new IllegalArgumentException("hierarchy must have at least one dimension");
        }
        this.hierarchy = List.copyOf(hierarchy);
    }

    public List<Dimension> hierarchy() {
        return hierarchy;
    }

    /** Adds one record's measures to the root and every node on the record's dimension path. */
    public void apply(RiskRecord record) {
        addAlongPath(record, record.riskMeasureValue(), 1);
    }

    /**
     * Applies an intraday delta to the affected branch only — no full recompute.
     * Returns the new state of exactly the cells the delta touched (root plus
     * one node per hierarchy level), for pushing to live clients.
     */
    public List<AggregateCellUpdate> applyDelta(RiskDelta delta) {
        return addAlongPath(delta, delta.riskMeasureDelta(), 0);
    }

    private List<AggregateCellUpdate> addAlongPath(RiskDimensions dims, double measureDelta, long countDelta) {
        List<AggregateCellUpdate> touched = new ArrayList<>(hierarchy.size() + 1);
        List<String> path = new ArrayList<>(hierarchy.size());
        Node node = root;
        node.add(measureDelta, countDelta);
        touched.add(new AggregateCellUpdate(path, node.measureSum.sum(), node.count.sum()));
        for (Dimension dimension : hierarchy) {
            String value = dimension.valueOf(dims);
            path.add(value);
            node = node.children.computeIfAbsent(value, k -> new Node());
            node.add(measureDelta, countDelta);
            touched.add(new AggregateCellUpdate(path, node.measureSum.sum(), node.count.sum()));
        }
        return touched;
    }

    /** Immutable point-in-time copy of the whole tree, children sorted by name. */
    public AggregateNodeDto snapshot() {
        return toDto(ROOT_NAME, root);
    }

    private AggregateNodeDto toDto(String name, Node node) {
        List<AggregateNodeDto> children = new ArrayList<>(node.children.size());
        for (Map.Entry<String, Node> child : node.children.entrySet()) {
            children.add(toDto(child.getKey(), child.getValue()));
        }
        children.sort(Comparator.comparing(AggregateNodeDto::name));
        return new AggregateNodeDto(name, node.measureSum.sum(), node.count.sum(), List.copyOf(children));
    }

    private static final class Node {
        final ConcurrentHashMap<String, Node> children = new ConcurrentHashMap<>();
        final DoubleAdder measureSum = new DoubleAdder();
        final LongAdder count = new LongAdder();

        void add(double measureDelta, long countDelta) {
            measureSum.add(measureDelta);
            count.add(countDelta);
        }
    }
}
