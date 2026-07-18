package com.bank.risk.aggregator.ingestion;

import com.bank.risk.aggregator.model.RiskRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Parses risk CSV files with the header:
 * tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf
 *
 * Malformed rows are logged and skipped — a bad row must never abort the load.
 */
@Component
public class CsvRiskRecordParser {

    private static final Logger log = LoggerFactory.getLogger(CsvRiskRecordParser.class);

    private static final int EXPECTED_COLUMNS = 9;
    private static final String EXPECTED_HEADER =
            "tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf";

    public List<RiskRecord> parse(Path csvFile) {
        try (Stream<String> lines = Files.lines(csvFile)) {
            return parseLines(lines, csvFile.getFileName().toString());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read CSV file " + csvFile, e);
        }
    }

    List<RiskRecord> parseLines(Stream<String> lines, String sourceName) {
        List<RiskRecord> records = new ArrayList<>();
        int[] lineNumber = {0};
        int[] skipped = {0};

        lines.forEach(line -> {
            lineNumber[0]++;
            if (lineNumber[0] == 1) {
                if (!EXPECTED_HEADER.equals(line.strip())) {
                    log.warn("{}: unexpected header '{}', expected '{}' — continuing with positional columns",
                            sourceName, line, EXPECTED_HEADER);
                }
                return;
            }
            if (line.isBlank()) {
                return;
            }
            RiskRecord record = parseLine(line, sourceName, lineNumber[0]);
            if (record != null) {
                records.add(record);
            } else {
                skipped[0]++;
            }
        });

        log.info("{}: parsed {} records, skipped {} malformed rows", sourceName, records.size(), skipped[0]);
        return records;
    }

    private RiskRecord parseLine(String line, String sourceName, int lineNumber) {
        String[] cols = line.split(",", -1);
        if (cols.length != EXPECTED_COLUMNS) {
            log.warn("{}:{}: expected {} columns but got {} — row skipped",
                    sourceName, lineNumber, EXPECTED_COLUMNS, cols.length);
            return null;
        }
        try {
            return new RiskRecord(
                    cols[0].strip(),
                    cols[1].strip(),
                    cols[2].strip(),
                    cols[3].strip(),
                    cols[4].strip(),
                    cols[5].strip(),
                    Double.parseDouble(cols[6].strip()),
                    Double.parseDouble(cols[7].strip()),
                    Instant.parse(cols[8].strip()));
        } catch (RuntimeException e) {
            log.warn("{}:{}: malformed row ({}) — row skipped", sourceName, lineNumber, e.getMessage());
            return null;
        }
    }
}
