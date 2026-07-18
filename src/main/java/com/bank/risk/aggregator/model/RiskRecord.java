package com.bank.risk.aggregator.model;

import java.time.Instant;

/**
 * Canonical trade/risk record. One row of the EOD CSV load or one intraday delta.
 * Doubles (not BigDecimal) are deliberate: this is an aggregation/analytics view,
 * not a book of record, and matches ActivePivot's own double-based measures.
 */
public record RiskRecord(
        String tradeId,
        String book,
        String desk,
        String currency,
        String riskFactor,
        String tenor,
        double notional,
        double riskMeasureValue,
        Instant asOf) implements RiskDimensions {

    public RiskRecord {
        requireNonBlank(tradeId, "tradeId");
        requireNonBlank(book, "book");
        requireNonBlank(desk, "desk");
        requireNonBlank(currency, "currency");
        requireNonBlank(riskFactor, "riskFactor");
        requireNonBlank(tenor, "tenor");
        if (asOf == null) {
            throw new IllegalArgumentException("asOf must not be null");
        }
        if (!Double.isFinite(notional) || !Double.isFinite(riskMeasureValue)) {
            throw new IllegalArgumentException("notional and riskMeasureValue must be finite");
        }
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
