package com.bank.risk.aggregator.api;

import com.bank.risk.aggregator.aggregation.AggregateNodeDto;
import com.bank.risk.aggregator.aggregation.RollupTree;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/aggregates")
public class AggregateController {

    private final RollupTree rollupTree;

    public AggregateController(RollupTree rollupTree) {
        this.rollupTree = rollupTree;
    }

    @GetMapping
    public AggregateNodeDto aggregates() {
        return rollupTree.snapshot();
    }
}
