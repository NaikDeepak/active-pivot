package com.bank.risk.aggregator.store;

import com.bank.risk.aggregator.model.RiskDelta;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Every intraday delta applied this session, in arrival order. Replayed on top
 * of {@link RiskRecordStore} so a rollup hierarchy change doesn't lose
 * intraday moves.
 */
@Component
public class DeltaLog {

    private final List<RiskDelta> deltas = new CopyOnWriteArrayList<>();

    public void record(RiskDelta delta) {
        deltas.add(delta);
    }

    public List<RiskDelta> all() {
        return List.copyOf(deltas);
    }
}
