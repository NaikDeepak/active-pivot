# Risk Aggregator — In-House ActivePivot Replacement (Phase 1)

In-memory risk aggregation service replacing ActiveViam ActivePivot for the live intraday
risk view. Java 21 / Spring Boot backend holds a concurrent rollup tree (book → desk → risk
factor); EOD CSVs seed it, Kafka deltas update only the touched branches, and changed cells
are pushed over WebSocket/STOMP to a React + AG Grid Community front end.

## Why (cost narrative for stakeholders)

- ActivePivot license spend is recurring and sized for far more capability than the trader
  live-view actually uses.
- This build targets the ~50% of ActivePivot value that matters day-to-day — live aggregated
  risk in a web grid, updating within 1–2 seconds of an intraday delta — on a zero-license
  stack (Spring Boot, Kafka client, AG Grid Community).
- Everything else ActivePivot does (MDX/XMLA, Excel pivots, generic cube modeling) is
  deliberately deferred until this phase proves value. No speculative build-out.

## What's built

| Piece | Detail |
|---|---|
| EOD ingestion | CSV parser + startup loader; malformed rows logged and skipped, never fatal |
| Rollup engine | `ConcurrentHashMap` + `DoubleAdder` tree; lock-free concurrent updates; sum + trade count |
| Intraday path | Kafka consumer applies deltas to affected branch only — no recompute; poison messages skipped |
| Live push | One STOMP frame per delta on `/topic/aggregates`, containing only the touched cells |
| REST | `GET /api/aggregates` — full rollup snapshot |
| UI | React + AG Grid Community; server-tree drill-down (book → desk → risk factor), live cell flash, TOTAL pinned row |

Note: AG Grid row grouping is Enterprise-only. The grid instead renders the server's rollup
tree with expand/collapse — same drill-down UX, zero license cost, and no client-side
aggregation to drift from the server.

## Deliberately deferred

MDX/XMLA support, Excel/Tableau connectivity, EOD-vs-intraday reconciliation beyond
"yesterday's snapshot + today's deltas", multi-node scaling (Ignite/Pinot), authentication /
authorization (incl. `/ws` origin lockdown), HA/failover, historical data beyond the demo
set, database persistence.

## Running the demo

Prereqs: Java 21, Maven, Node 20+, Docker.

```bash
# 1. Kafka (single-node KRaft)
docker compose -f demo/docker-compose.yml up -d

# 2. Synthetic EOD data (500 trades)
mvn -q compile exec:java -Dexec.mainClass=com.bank.risk.aggregator.demo.SyntheticDataGenerator \
    -Dexec.args="eod data/eod/eod-demo.csv 500"

# 3. Backend (loads data/eod/*.csv at startup)
mvn spring-boot:run

# 4. Front end — http://localhost:5173
cd frontend && npm install && npm run dev

# 5. Intraday deltas (2/sec, Ctrl-C to stop)
mvn -q exec:java -Dexec.mainClass=com.bank.risk.aggregator.demo.SyntheticDataGenerator \
    -Dexec.args="stream localhost:9092 risk-deltas-intraday 2"
```

## Smoke checklist

1. `mvn test` — all green.
2. Backend log shows `Loaded 500 records from eod-demo.csv`.
3. `curl localhost:8080/api/aggregates` — TOTAL with 500 trades, books under it.
4. Grid at `localhost:5173` shows `● live`, TOTAL row, expandable books.
5. Start delta stream — Risk (sum) cells flash and change within ~1–2s; trade counts stay
   fixed (deltas move measures only, by design).
6. Send garbage to the topic — service logs a warning, keeps running:
   `docker exec -i risk-aggregator-kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic risk-deltas-intraday <<< 'not json'`
7. Stop Kafka container mid-stream — backend logs consumer warnings, REST/UI keep serving;
   restart container, stream resumes.

## Layout

```
src/main/java/com/bank/risk/aggregator/
  model/        RiskRecord, RiskDelta, RiskDimensions
  ingestion/    CsvRiskRecordParser, EodCsvStartupLoader, IntradayDeltaConsumer
  aggregation/  RollupTree, Dimension, AggregateNodeDto, AggregateCellUpdate
  push/         AggregatePublisher, (config/) WebSocketConfig
  demo/         SyntheticDataGenerator (not part of the running service)
frontend/       Vite + React + AG Grid Community UI
demo/           docker-compose.yml (Kafka)
```
