package com.bank.risk.aggregator.ingestion;

import com.bank.risk.aggregator.aggregation.AggregateCellUpdate;
import com.bank.risk.aggregator.aggregation.RollupTree;
import com.bank.risk.aggregator.push.AggregatePublisher;
import com.bank.risk.aggregator.store.DeltaLog;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class IntradayDeltaConsumerTest {

    private final ObjectMapper mapper = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private final RollupTree tree = new RollupTree();
    private final AggregatePublisher publisher = mock(AggregatePublisher.class);
    private final DeltaLog deltaLog = new DeltaLog();
    private final IntradayDeltaConsumer consumer = new IntradayDeltaConsumer(mapper, tree, publisher, deltaLog);

    private static final String VALID = """
            {"tradeId":"T-1","book":"RATES-LDN-1","desk":"RATES","currency":"USD",
             "riskFactor":"USD.SOFR","tenor":"5Y","riskMeasureDelta":42.5,
             "asOf":"2026-07-17T10:00:00Z"}""";

    @Test
    void validMessageIsAppliedToTree() {
        consumer.onMessage(VALID);

        assertThat(tree.snapshot().riskMeasureSum()).isEqualTo(42.5);
        assertThat(tree.snapshot().tradeCount()).isZero();
    }

    @Test
    void validMessagePublishesExactlyTheTouchedCells() {
        consumer.onMessage(VALID);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AggregateCellUpdate>> captor = ArgumentCaptor.forClass(List.class);
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue()).extracting(AggregateCellUpdate::path).containsExactly(
                List.of(),
                List.of("RATES-LDN-1"),
                List.of("RATES-LDN-1", "RATES"),
                List.of("RATES-LDN-1", "RATES", "USD.SOFR"));
    }

    @Test
    void malformedJsonIsSkippedWithoutThrowing() {
        assertThatCode(() -> consumer.onMessage("{not json at all")).doesNotThrowAnyException();
        assertThat(tree.snapshot().riskMeasureSum()).isZero();
        verifyNoInteractions(publisher);
    }

    @Test
    void messageFailingValidationIsSkippedWithoutThrowing() {
        String blankBook = VALID.replace("\"RATES-LDN-1\"", "\"\"");

        assertThatCode(() -> consumer.onMessage(blankBook)).doesNotThrowAnyException();
        assertThat(tree.snapshot().riskMeasureSum()).isZero();
    }

    @Test
    void nullPayloadIsSkippedWithoutThrowing() {
        assertThatCode(() -> consumer.onMessage(null)).doesNotThrowAnyException();
        assertThat(tree.snapshot().riskMeasureSum()).isZero();
    }
}
