package com.bank.risk.aggregator.ingestion;

import com.bank.risk.aggregator.aggregation.AggregateCellUpdate;
import com.bank.risk.aggregator.aggregation.RollupTree;
import com.bank.risk.aggregator.model.RiskDelta;
import com.bank.risk.aggregator.push.AggregatePublisher;
import com.bank.risk.aggregator.store.DeltaLog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Consumes intraday risk-delta JSON messages and applies them to the rollup
 * tree. Payloads are parsed manually from String so a poison message can never
 * wedge the listener — bad messages are logged and skipped, the offset moves on.
 */
@Component
public class IntradayDeltaConsumer {

    private static final Logger log = LoggerFactory.getLogger(IntradayDeltaConsumer.class);

    private final ObjectMapper objectMapper;
    private final RollupTree rollupTree;
    private final AggregatePublisher publisher;
    private final DeltaLog deltaLog;

    public IntradayDeltaConsumer(ObjectMapper objectMapper, RollupTree rollupTree, AggregatePublisher publisher,
                                  DeltaLog deltaLog) {
        this.objectMapper = objectMapper;
        this.rollupTree = rollupTree;
        this.publisher = publisher;
        this.deltaLog = deltaLog;
    }

    @KafkaListener(topics = "${risk.kafka.intraday-topic}", autoStartup = "${risk.kafka.auto-start:true}")
    public void onMessage(String payload) {
        RiskDelta delta = parse(payload);
        if (delta == null) {
            return;
        }
        deltaLog.record(delta);
        List<AggregateCellUpdate> touched = rollupTree.applyDelta(delta);
        publisher.publish(touched);
        log.debug("Applied delta {} for {}: {} cells updated",
                delta.riskMeasureDelta(), delta.tradeId(), touched.size());
    }

    private RiskDelta parse(String payload) {
        try {
            return objectMapper.readValue(payload, RiskDelta.class);
        } catch (Exception e) {
            log.warn("Malformed intraday delta message — skipped ({}): {}", e.getMessage(), abbreviate(payload));
            return null;
        }
    }

    private static String abbreviate(String payload) {
        if (payload == null) {
            return "<null>";
        }
        return payload.length() <= 200 ? payload : payload.substring(0, 200) + "…";
    }
}
