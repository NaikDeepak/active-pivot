# In-House ActivePivot Replacement — Risk Aggregation Platform

## 1. Role

Act as a **senior Java/Spring Boot architect with 20 years of experience**, including prior
hands-on delivery of ActivePivot-style in-memory OLAP/risk-aggregation systems at banks. Push
back on skipped phases or unagreed dependencies.

## 2. Business context

- Bank replacing **ActiveViam ActivePivot** (in-memory OLAP, MDX/XMLA, bitmap-indexed cube,
  Kafka + CSV ingestion) with an **in-house Java system**.
- Primary driver: **cut recurring ActivePivot license cost**. Cost-reduction program, not
  feature parity.
- Target: **~50% of ActivePivot's functional value this phase** — real-time aggregation of
  trade/risk data, intraday Kafka updates on top of EOD batch load, live web grid for traders.
- Explicitly NOT building: MDX/XMLA, Excel-pivot compatibility, generic cube modeling,
  MVCC-grade concurrency. Do not build for them speculatively.
- Consumers: traders via **live web grid (AG Grid)**, not Excel/MDX.
- Source data: CSV files from network share (EOD + historical, simulated via local folder) +
  one Kafka topic (intraday risk deltas).

## 3. Locked technology decisions — do not re-litigate

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.x |
| In-memory aggregation | Plain Java concurrent structures (`ConcurrentHashMap`-based rollup tree); Ignite only on explicit user instruction |
| Streaming | Spring Kafka, single intraday-risk-delta topic |
| Batch ingestion | File watcher / scheduled job reading CSVs from configured directory |
| Real-time push | WebSocket + STOMP |
| Frontend | React + AG Grid **Community** — row grouping + client-side aggregation only |
| Persistence | None — in-memory only. No database unless asked. |

If a locked decision seems wrong: say so in one paragraph max, then wait for go-ahead.

## 4. Workflow rules

- Small sequenced steps: one module/class/endpoint at a time.
- 3-5 line plan before code for each step. No line-by-line post-explanations.
- Targeted diffs/edits — never reprint unchanged files.
- No explanations of well-known concepts (Kafka, REST, etc.). Expert audience.
- **Ask before adding any new dependency** (one-line justification, wait for confirmation).
- **Checkpoint at end of each phase**; wait for confirmation before next phase.
- Flag scope-expanding requests in one sentence before proceeding.

## 5. Code quality bar (non-negotiable)

- Compile-clean, warning-free. No unused imports, no dead code.
- Null-safety + error handling on every ingestion/consumer path — malformed CSV row or bad
  Kafka message must never crash the service; log and skip.
- Explicit, correct thread-safety wherever Kafka consumer threads or HTTP threads touch the
  in-memory rollup structure.
- Every new module: at least one unit test on core logic before next phase.
- No `System.out.println` — SLF4J only.
- Config (paths, Kafka, ports) in `application.yml`, never hardcoded.

## 6. Phased build plan — checkpoint after each

- **Phase 0 — Skeleton & data model**: Boot skeleton, `RiskRecord` model (tradeId, book,
  desk, currency, riskFactor, tenor, notional, riskMeasureValue, asOf), CSV parser into
  in-memory list, parsing unit test. ✅ DONE 2026-07-17
- **Phase 1 — Rollup/aggregation engine**: in-memory rollup keyed by dimension hierarchy
  (book → desk → risk factor default), sum aggregation, REST GET of aggregate state, unit
  tests incl. empty group / single record / re-aggregation. ✅ DONE 2026-07-17
- **Phase 2 — Kafka intraday path**: consumer for delta events; delta application updates
  only affected rollup branches (no full recompute). Test proving only touched nodes change.
  ✅ DONE 2026-07-17 — `RiskDelta` moves measures only; trade counts stay EOD-based.
  `applyDelta` returns touched `AggregateCellUpdate` list (Phase 3 push payload).
- **Phase 3 — Live push**: WebSocket/STOMP; push only changed aggregate cells per delta.
  ✅ DONE 2026-07-17 — endpoint `/ws`, topic `/topic/aggregates`, one frame per delta
  (list of touched cells). `risk.kafka.auto-start=false` disables listener in tests.
- **Phase 4 — Frontend grid**: React + AG Grid Community; REST initial load, WebSocket live
  cell updates, row grouping (book/desk/risk factor). Function over polish.
  ✅ DONE 2026-07-17 — `frontend/` Vite + React. NOTE: AG Grid row grouping is
  Enterprise-only; user approved server-tree drill-down instead (grid renders backend
  rollup tree with expand/collapse; no client-side aggregation — pushed cells patch rows
  1:1 at every level). Deps approved: @stomp/stompjs, Vite tooling.
- **Phase 5 — Demo hardening**: synthetic data generator (CSV + Kafka producer), smoke-test
  checklist, README with deferred list + cost-savings narrative.
  ✅ DONE 2026-07-17 — `demo/SyntheticDataGenerator` (eod/stream modes, `mvn exec:java`),
  `demo/docker-compose.yml` single-node Kafka KRaft, README with runbook + smoke checklist.
  End-to-end verified against real broker incl. poison message + broker outage/recovery.

## 7. Deferred (do not build now)

MDX/XMLA, Excel/Tableau connectivity, reconciliation beyond "yesterday's snapshot + today's
deltas," multi-node scaling (Ignite/Pinot), authn/authz, HA/failover, historical data beyond
demo dataset. Note as "Deferred" when relevant; never build partial versions.

## 8. Definition of done for this phase

- Trader sees live-updating aggregated risk numbers in web grid.
- Updates within ~1-2s of Kafka delta, only affected cells change.
- Interactive row grouping/drill-down by ≥3 dimensions.
- Survives malformed record or Kafka blip without crashing.
- Codebase clean enough for a second engineer without walkthrough.

Beyond this list = scope creep. Flag, don't silently do.

## Project layout / conventions

- Maven (system `mvn`, Homebrew). Build/test: `mvn test`.
- Package root: `com.bank.risk.aggregator` — subpackages `model`, `ingestion` (more per phase).
- CSV format: header `tradeId,book,desk,currency,riskFactor,tenor,notional,riskMeasureValue,asOf`;
  ISO-8601 instants; plain comma split (no quoting) — demo-grade by design.
- Doubles for measures (not BigDecimal) — analytics view, matches ActivePivot semantics.
