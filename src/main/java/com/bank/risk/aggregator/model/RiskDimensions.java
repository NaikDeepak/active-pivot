package com.bank.risk.aggregator.model;

/**
 * Common view over the dimension fields shared by EOD records and intraday
 * deltas, so the rollup tree can walk either along the same hierarchy.
 */
public interface RiskDimensions {

    String book();

    String desk();

    String currency();

    String riskFactor();

    String tenor();
}
