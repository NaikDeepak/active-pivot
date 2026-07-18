package com.bank.risk.aggregator.aggregation;

import java.util.List;

/**
 * Immutable snapshot of one rollup node, safe to serialize to JSON.
 * The root node has name "TOTAL" and carries the grand total.
 */
public record AggregateNodeDto(
        String name,
        double riskMeasureSum,
        long tradeCount,
        List<AggregateNodeDto> children) {
}
