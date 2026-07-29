package com.bank.risk.aggregator.store;

import com.bank.risk.aggregator.model.RiskRecord;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Every EOD RiskRecord loaded this session. Backs the raw-record browser view
 * and lets the rollup tree be replayed from scratch when its hierarchy changes.
 */
@Component
public class RiskRecordStore {

    private final List<RiskRecord> records = new CopyOnWriteArrayList<>();

    public void addAll(List<RiskRecord> newRecords) {
        records.addAll(newRecords);
    }

    public List<RiskRecord> all() {
        return List.copyOf(records);
    }
}
