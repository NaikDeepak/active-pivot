package com.bank.risk.aggregator.api;

import com.bank.risk.aggregator.aggregation.AggregateNodeDto;
import com.bank.risk.aggregator.aggregation.Dimension;
import com.bank.risk.aggregator.aggregation.RollupTree;
import com.bank.risk.aggregator.store.DeltaLog;
import com.bank.risk.aggregator.store.RiskRecordStore;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/aggregates")
public class AggregateController {

    private final RollupTree rollupTree;
    private final RiskRecordStore recordStore;
    private final DeltaLog deltaLog;

    public AggregateController(RollupTree rollupTree, RiskRecordStore recordStore, DeltaLog deltaLog) {
        this.rollupTree = rollupTree;
        this.recordStore = recordStore;
        this.deltaLog = deltaLog;
    }

    @GetMapping
    public AggregateNodeDto aggregates() {
        return rollupTree.snapshot();
    }

    @GetMapping("/hierarchy")
    public List<Dimension> hierarchy() {
        return rollupTree.hierarchy();
    }

    /**
     * Rebuilds the rollup grid under a new row-grouping order, e.g. picking
     * Desk before Book. Full recompute — fine here since it's a rare, explicit
     * user action, unlike the per-delta path.
     */
    @PostMapping("/hierarchy")
    public ResponseEntity<AggregateNodeDto> reconfigure(@RequestBody HierarchyRequest request) {
        List<Dimension> dimensions;
        try {
            dimensions = request.dimensions().stream().map(Dimension::valueOf).toList();
            rollupTree.reconfigure(dimensions, recordStore.all(), deltaLog.all());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(rollupTree.snapshot());
    }

    public record HierarchyRequest(List<String> dimensions) {
    }
}
