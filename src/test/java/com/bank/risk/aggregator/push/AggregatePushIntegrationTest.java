package com.bank.risk.aggregator.push;

import com.bank.risk.aggregator.aggregation.AggregateCellUpdate;
import com.bank.risk.aggregator.ingestion.IntradayDeltaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end push path: delta in via consumer → rollup tree → STOMP frame out
 * to a real WebSocket client. Kafka listener is disabled — the consumer method
 * is invoked directly, which is exactly what the listener container would do.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "risk.kafka.auto-start=false",
                "risk.ingestion.csv-directory=./no-such-dir-integration-test"
        })
class AggregatePushIntegrationTest {

    private static final String VALID_DELTA = """
            {"tradeId":"T-1","book":"RATES-LDN-1","desk":"RATES","currency":"USD",
             "riskFactor":"USD.SOFR","tenor":"5Y","riskMeasureDelta":42.5,
             "asOf":"2026-07-17T10:00:00Z"}""";

    @LocalServerPort
    private int port;

    @Autowired
    private IntradayDeltaConsumer consumer;

    @Test
    void deltaIsPushedToSubscribedStompClientAsTouchedCellsOnly() throws Exception {
        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new MappingJackson2MessageConverter());

        BlockingQueue<AggregateCellUpdate[]> received = new LinkedBlockingQueue<>();

        StompSession session = stompClient
                .connectAsync("ws://localhost:" + port + "/ws", new StompSessionHandlerAdapter() { })
                .get(5, TimeUnit.SECONDS);
        session.subscribe(AggregatePublisher.DESTINATION, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return AggregateCellUpdate[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((AggregateCellUpdate[]) payload);
            }
        });
        // simple broker registers subscriptions asynchronously; give it a beat
        Thread.sleep(200);

        consumer.onMessage(VALID_DELTA);

        AggregateCellUpdate[] frame = received.poll(5, TimeUnit.SECONDS);
        assertThat(frame).isNotNull();
        assertThat(frame).extracting(AggregateCellUpdate::path).containsExactly(
                List.of(),
                List.of("RATES-LDN-1"),
                List.of("RATES-LDN-1", "RATES"),
                List.of("RATES-LDN-1", "RATES", "USD.SOFR"));
        assertThat(frame).allSatisfy(cell -> assertThat(cell.riskMeasureSum()).isEqualTo(42.5));

        session.disconnect();
        stompClient.stop();
    }
}
