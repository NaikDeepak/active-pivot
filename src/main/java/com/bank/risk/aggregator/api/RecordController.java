package com.bank.risk.aggregator.api;

import com.bank.risk.aggregator.aggregation.Dimension;
import com.bank.risk.aggregator.model.RiskRecord;
import com.bank.risk.aggregator.store.RiskRecordStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only flat view over the raw EOD records loaded this session, and the
 * dimensions available for the aggregate grid's row-grouping picker.
 */
@RestController
public class RecordController {

    private final RiskRecordStore recordStore;

    public RecordController(RiskRecordStore recordStore) {
        this.recordStore = recordStore;
    }

    @GetMapping("/api/records")
    public List<RiskRecord> records() {
        return recordStore.all();
    }

    @GetMapping("/api/dimensions")
    public Dimension[] dimensions() {
        return Dimension.values();
    }
}
