package com.bank.risk.aggregator.push;

import com.bank.risk.aggregator.aggregation.AggregateCellUpdate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Pushes the cells touched by a delta — and only those — to subscribed
 * clients as a single STOMP frame on /topic/aggregates.
 */
@Component
public class AggregatePublisher {

    public static final String DESTINATION = "/topic/aggregates";

    private static final Logger log = LoggerFactory.getLogger(AggregatePublisher.class);

    private final SimpMessagingTemplate messagingTemplate;

    public AggregatePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publish(List<AggregateCellUpdate> touchedCells) {
        if (touchedCells.isEmpty()) {
            return;
        }
        try {
            messagingTemplate.convertAndSend(DESTINATION, touchedCells);
        } catch (RuntimeException e) {
            // a push failure must never take down the ingestion path
            log.error("Failed to publish {} cell updates to {}", touchedCells.size(), DESTINATION, e);
        }
    }
}
