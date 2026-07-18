package com.bank.risk.aggregator.aggregation;

import java.util.List;

/**
 * New state of one aggregate cell after a delta was applied. {@code path} is
 * the dimension-value path from the root (empty list = grand total). These are
 * exactly the cells a delta touched — Phase 3 pushes them to clients as-is.
 */
public record AggregateCellUpdate(
        List<String> path,
        double riskMeasureSum,
        long tradeCount) {

    public AggregateCellUpdate {
        path = List.copyOf(path);
    }
}
