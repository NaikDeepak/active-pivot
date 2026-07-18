package com.bank.risk.aggregator.aggregation;

import com.bank.risk.aggregator.model.RiskDimensions;

import java.util.function.Function;

/**
 * Dimensions a rollup hierarchy can be keyed by. The hierarchy is an ordered
 * list of these, e.g. BOOK → DESK → RISK_FACTOR.
 */
public enum Dimension {
    BOOK(RiskDimensions::book),
    DESK(RiskDimensions::desk),
    CURRENCY(RiskDimensions::currency),
    RISK_FACTOR(RiskDimensions::riskFactor),
    TENOR(RiskDimensions::tenor);

    private final Function<RiskDimensions, String> extractor;

    Dimension(Function<RiskDimensions, String> extractor) {
        this.extractor = extractor;
    }

    public String valueOf(RiskDimensions record) {
        return extractor.apply(record);
    }
}
