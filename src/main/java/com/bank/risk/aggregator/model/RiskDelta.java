package com.bank.risk.aggregator.model;

import java.time.Instant;

/**
 * One intraday risk delta from Kafka: adjusts the risk measure on the given
 * dimension path by {@code riskMeasureDelta}. Deltas move measures only —
 * trade counts stay EOD-based (new-trade events are deferred).
 */
public record RiskDelta(
        String tradeId,
        String book,
        String desk,
        String currency,
        String riskFactor,
        String tenor,
        double riskMeasureDelta,
        Instant asOf) implements RiskDimensions {

    public RiskDelta {
        requireNonBlank(tradeId, "tradeId");
        requireNonBlank(book, "book");
        requireNonBlank(desk, "desk");
        requireNonBlank(currency, "currency");
        requireNonBlank(riskFactor, "riskFactor");
        requireNonBlank(tenor, "tenor");
        if (asOf == null) {
            throw new IllegalArgumentException("asOf must not be null");
        }
        if (!Double.isFinite(riskMeasureDelta)) {
            throw new IllegalArgumentException("riskMeasureDelta must be finite");
        }
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
