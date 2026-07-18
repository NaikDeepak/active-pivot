package com.bank.risk.aggregator.ingestion;

import com.bank.risk.aggregator.model.RiskRecord;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class CsvRiskRecordParserTest {

    private final CsvRiskRecordParser parser = new CsvRiskRecordParser();

    @Test
    void parsesValidRowsAndSkipsMalformedOnes() throws Exception {
        Path sample = Path.of(getClass().getResource("/sample-risk.csv").toURI());

        List<RiskRecord> records = parser.parse(sample);

        // sample file: 9 data rows, 3 malformed (short row, bad notional, bad timestamp)
        assertThat(records).hasSize(6);
        assertThat(records).extracting(RiskRecord::tradeId)
                .containsExactly("T-1001", "T-1002", "T-1003", "T-1004", "T-1005", "T-1008");
    }

    @Test
    void mapsAllFieldsCorrectly() {
        List<RiskRecord> records = parser.parseLines(Stream.of(
                "tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf",
                "T-42,RATES-LDN-1,RATES,USD,USD.SOFR,5Y,10000000,-12500.50,2026-07-16T17:00:00Z"),
                "inline");

        assertThat(records).hasSize(1);
        RiskRecord r = records.get(0);
        assertThat(r.tradeId()).isEqualTo("T-42");
        assertThat(r.book()).isEqualTo("RATES-LDN-1");
        assertThat(r.desk()).isEqualTo("RATES");
        assertThat(r.currency()).isEqualTo("USD");
        assertThat(r.riskFactor()).isEqualTo("USD.SOFR");
        assertThat(r.tenor()).isEqualTo("5Y");
        assertThat(r.notional()).isEqualTo(10_000_000d);
        assertThat(r.riskMeasureValue()).isEqualTo(-12_500.50d);
        assertThat(r.asOf()).isEqualTo(Instant.parse("2026-07-16T17:00:00Z"));
    }

    @Test
    void skipsBlankLinesAndBlankMandatoryFields() {
        List<RiskRecord> records = parser.parseLines(Stream.of(
                "tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf",
                "",
                " ,RATES-LDN-1,RATES,USD,USD.SOFR,5Y,1,1,2026-07-16T17:00:00Z",
                "T-1,RATES-LDN-1,RATES,USD,USD.SOFR,5Y,1,1,2026-07-16T17:00:00Z"),
                "inline");

        assertThat(records).extracting(RiskRecord::tradeId).containsExactly("T-1");
    }

    @Test
    void emptyFileYieldsEmptyList() {
        List<RiskRecord> records = parser.parseLines(Stream.of(
                "tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf"),
                "inline");

        assertThat(records).isEmpty();
    }
}
