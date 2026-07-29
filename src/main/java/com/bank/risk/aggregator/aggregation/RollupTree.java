package com.bank.risk.aggregator.aggregation;

import com.bank.risk.aggregator.model.RiskDelta;
import com.bank.risk.aggregator.model.RiskDimensions;
import com.bank.risk.aggregator.model.RiskRecord;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory rollup tree over a dimension hierarchy (default BOOK → DESK → RISK_FACTOR).
 *
 * Concurrency model: every entry point that reads or writes {@code root}/{@code
 * hierarchy} is {@code synchronized} on the tree instance. This is required so
 * {@link #reconfigure} can atomically swap in a freshly-replayed tree without a
 * concurrent Kafka delta being applied to a half-swapped state; per-node adds
 * are cheap enough that the lock isn't a bottleneck at this scale. {@link
 * #snapshot()} still hands out an immutable point-in-time copy.
 */
@Component
public class RollupTree {

    static final String ROOT_NAME = "TOTAL";

    private List<Dimension> hierarchy;
    private Node root = new Node();

    public RollupTree() {
        this(List.of(Dimension.BOOK, Dimension.DESK, Dimension.RISK_FACTOR));
    }

    public RollupTree(List<Dimension> hierarchy) {
        this.hierarchy = validated(hierarchy);
    }

    private static List<Dimension> validated(List<Dimension> hierarchy) {
        if (hierarchy == null || hierarchy.isEmpty()) {
            throw new IllegalArgumentException("hierarchy must have at least one dimension");
        }
        return List.copyOf(hierarchy);
    }

    public synchronized List<Dimension> hierarchy() {
        return hierarchy;
    }

    /** Adds one record's measures to the root and every node on the record's dimension path. */
    public synchronized void apply(RiskRecord record) {
        addAlongPath(root, hierarchy, record, record.riskMeasureValue(), 1);
    }

    /**
     * Applies an intraday delta to the affected branch only — no full recompute.
     * Returns the new state of exactly the cells the delta touched (root plus
     * one node per hierarchy level), for pushing to live clients.
     */
    public synchronized List<AggregateCellUpdate> applyDelta(RiskDelta delta) {
        return addAlongPath(root, hierarchy, delta, delta.riskMeasureDelta(), 0);
    }

    /**
     * Rebuilds the tree under a new dimension order by replaying every EOD
     * record then every applied delta from scratch, and atomically swaps it in.
     * A full recompute — acceptable because it only runs on an explicit, rare
     * hierarchy change from the UI, never per-delta.
     */
    public synchronized void reconfigure(List<Dimension> newHierarchy, List<RiskRecord> records, List<RiskDelta> deltas) {
        List<Dimension> newHierarchyValidated = validated(newHierarchy);
        Node newRoot = new Node();
        for (RiskRecord record : records) {
            addAlongPath(newRoot, newHierarchyValidated, record, record.riskMeasureValue(), 1);
        }
        for (RiskDelta delta : deltas) {
            addAlongPath(newRoot, newHierarchyValidated, delta, delta.riskMeasureDelta(), 0);
        }
        this.hierarchy = newHierarchyValidated;
        this.root = newRoot;
    }

    private static List<AggregateCellUpdate> addAlongPath(
            Node root, List<Dimension> hierarchy, RiskDimensions dims, double measureDelta, long countDelta) {
        List<AggregateCellUpdate> touched = new ArrayList<>(hierarchy.size() + 1);
        List<String> path = new ArrayList<>(hierarchy.size());
        Node node = root;
        node.add(measureDelta, countDelta);
        touched.add(new AggregateCellUpdate(path, node.measureSum, node.count));
        for (Dimension dimension : hierarchy) {
            String value = dimension.valueOf(dims);
            path.add(value);
            node = node.children.computeIfAbsent(value, k -> new Node());
            node.add(measureDelta, countDelta);
            touched.add(new AggregateCellUpdate(path, node.measureSum, node.count));
        }
        return touched;
    }

    /** Immutable point-in-time copy of the whole tree, children sorted by name. */
    public synchronized AggregateNodeDto snapshot() {
        return toDto(ROOT_NAME, root);
    }

    private AggregateNodeDto toDto(String name, Node node) {
        List<AggregateNodeDto> children = new ArrayList<>(node.children.size());
        for (Map.Entry<String, Node> child : node.children.entrySet()) {
            children.add(toDto(child.getKey(), child.getValue()));
        }
        children.sort(Comparator.comparing(AggregateNodeDto::name));
        return new AggregateNodeDto(name, node.measureSum, node.count, List.copyOf(children));
    }

    private static final class Node {
        final Map<String, Node> children = new HashMap<>();
        double measureSum;
        long count;

        void add(double measureDelta, long countDelta) {
            measureSum += measureDelta;
            count += countDelta;
        }
    }
}
