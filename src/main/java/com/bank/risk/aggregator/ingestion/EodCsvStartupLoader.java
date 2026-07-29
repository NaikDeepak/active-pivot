package com.bank.risk.aggregator.ingestion;

import com.bank.risk.aggregator.aggregation.RollupTree;
import com.bank.risk.aggregator.model.RiskRecord;
import com.bank.risk.aggregator.store.RiskRecordStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Loads all EOD CSV files from the configured directory into the rollup tree at
 * startup. Minimal wiring for now — a polling file watcher for late-arriving
 * files is deferred to demo hardening.
 */
@Component
public class EodCsvStartupLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EodCsvStartupLoader.class);

    private final CsvRiskRecordParser parser;
    private final RollupTree rollupTree;
    private final RiskRecordStore recordStore;
    private final Path csvDirectory;

    public EodCsvStartupLoader(CsvRiskRecordParser parser,
                               RollupTree rollupTree,
                               RiskRecordStore recordStore,
                               @Value("${risk.ingestion.csv-directory}") String csvDirectory) {
        this.parser = parser;
        this.rollupTree = rollupTree;
        this.recordStore = recordStore;
        this.csvDirectory = Path.of(csvDirectory);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!Files.isDirectory(csvDirectory)) {
            log.warn("EOD CSV directory {} does not exist — starting with empty aggregates", csvDirectory);
            return;
        }
        try (Stream<Path> files = Files.list(csvDirectory)) {
            files.filter(f -> f.getFileName().toString().endsWith(".csv"))
                    .sorted()
                    .forEach(this::loadFile);
        } catch (IOException e) {
            log.error("Failed to list EOD CSV directory {} — starting with empty aggregates", csvDirectory, e);
        }
    }

    private void loadFile(Path file) {
        try {
            List<RiskRecord> records = parser.parse(file);
            recordStore.addAll(records);
            records.forEach(rollupTree::apply);
            log.info("Loaded {} records from {}", records.size(), file.getFileName());
        } catch (RuntimeException e) {
            log.error("Failed to load {} — file skipped", file, e);
        }
    }
}
