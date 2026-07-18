package com.bank.risk.aggregator.demo;

import com.bank.risk.aggregator.model.RiskDelta;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.Random;

/**
 * Demo-only synthetic data generator. Not part of the running service.
 *
 * Usage (from repo root, after mvn compile):
 *   mvn -q exec:java -Dexec.mainClass=com.bank.risk.aggregator.demo.SyntheticDataGenerator \
 *       -Dexec.args="eod data/eod/eod-demo.csv 500"
 *   mvn -q exec:java -Dexec.mainClass=com.bank.risk.aggregator.demo.SyntheticDataGenerator \
 *       -Dexec.args="stream localhost:9092 risk-deltas-intraday 2"
 */
public final class SyntheticDataGenerator {

    private static final Logger log = LoggerFactory.getLogger(SyntheticDataGenerator.class);

    private static final List<String> BOOKS = List.of(
            "RATES-LDN-1", "RATES-LDN-2", "RATES-NY-1", "RATES-NY-2",
            "FX-LDN-1", "FX-NY-1", "CREDIT-LDN-1", "CREDIT-NY-1");
    private static final List<String> TENORS = List.of("SPOT", "2Y", "5Y", "10Y", "30Y");

    private final Random random;

    private SyntheticDataGenerator(long seed) {
        this.random = new Random(seed);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            log.error("Usage: eod <outputFile> <numRecords> | stream <bootstrapServers> <topic> <deltasPerSecond> [count]");
            System.exit(1);
        }
        SyntheticDataGenerator generator = new SyntheticDataGenerator(42);
        switch (args[0]) {
            case "eod" -> generator.writeEodCsv(Path.of(args[1]), Integer.parseInt(args[2]));
            case "stream" -> generator.streamDeltas(args[1], args[2], Double.parseDouble(args[3]),
                    args.length > 4 ? Long.parseLong(args[4]) : Long.MAX_VALUE);
            default -> {
                log.error("Unknown mode '{}'", args[0]);
                System.exit(1);
            }
        }
    }

    private void writeEodCsv(Path output, int numRecords) throws IOException {
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        Instant asOf = Instant.now();
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(output))) {
            out.println("tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf");
            for (int i = 1; i <= numRecords; i++) {
                String book = pick(BOOKS);
                String riskFactor = riskFactorFor(book);
                out.printf("T-%05d,%s,%s,%s,%s,%s,%.0f,%.2f,%s%n",
                        i, book, deskOf(book), currencyFor(riskFactor), riskFactor, pick(TENORS),
                        (1 + random.nextInt(50)) * 1_000_000d,
                        (random.nextDouble() - 0.4) * 50_000,
                        asOf);
            }
        }
        log.info("Wrote {} synthetic EOD records to {}", numRecords, output);
    }

    private void streamDeltas(String bootstrapServers, String topic, double perSecond, long count)
            throws InterruptedException {
        ObjectMapper mapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        long sleepMillis = (long) (1000 / perSecond);
        log.info("Streaming deltas to {} topic {} at {}/s — Ctrl-C to stop", bootstrapServers, topic, perSecond);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(props)) {
            for (long sent = 0; sent < count; sent++) {
                String book = pick(BOOKS);
                String riskFactor = riskFactorFor(book);
                RiskDelta delta = new RiskDelta(
                        "T-%05d".formatted(1 + random.nextInt(500)),
                        book, deskOf(book), currencyFor(riskFactor), riskFactor, pick(TENORS),
                        (random.nextDouble() - 0.5) * 2_000,
                        Instant.now());
                try {
                    producer.send(new ProducerRecord<>(topic, delta.tradeId(), mapper.writeValueAsString(delta)));
                } catch (IOException e) {
                    log.error("Failed to serialize delta — skipped", e);
                }
                Thread.sleep(sleepMillis);
            }
        }
    }

    private String pick(List<String> values) {
        return values.get(random.nextInt(values.size()));
    }

    private static String deskOf(String book) {
        return book.substring(0, book.indexOf('-'));
    }

    private static String currencyFor(String riskFactor) {
        return switch (riskFactor) {
            case "EURUSD", "EUR.ESTR", "ITRAXX.EUR" -> "EUR";
            case "GBPUSD" -> "GBP";
            case "USDJPY" -> "JPY";
            default -> "USD";
        };
    }

    private String riskFactorFor(String book) {
        return switch (deskOf(book)) {
            case "RATES" -> pick(List.of("USD.SOFR", "USD.LIBOR", "EUR.ESTR"));
            case "FX" -> pick(List.of("EURUSD", "GBPUSD", "USDJPY"));
            default -> pick(List.of("CDX.IG", "CDX.HY", "ITRAXX.EUR"));
        };
    }
}
