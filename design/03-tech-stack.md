# 03 · Tech stack

## 1. Principles

1. **As few containers as possible**: every container is one more thing that can die.
2. **Postgres also handles queueing, locking and idempotency**; no message broker.
3. **Explicit SQL in the exactly-once core**, so it can be explained line by line.

## 2. Stack

| Layer | Choice | Why |
| --- | --- | --- |
| Language / framework | **Java 21**, **Spring Boot 4.1** | LTS, virtual threads; web, actuator and env config built in |
| Build | **Gradle** multi-module | One command builds the whole repo |
| Database | **PostgreSQL 17**, **Flyway**, **`JdbcClient`** | Required by the task; advisory locks, `SKIP LOCKED`, `ON CONFLICT`; SQL stays visible in the core |
| Queue | **Inbox pattern in Postgres** ([§2.1](#21-inbox-pattern-in-postgres)) | Durable like the main data; no broker that can die |
| Poll schedule | **External cron job calling an API** ([§2.2](#22-poll-triggered-by-an-external-cron-job)) | Several instances never poll twice |
| Fault tolerance | **Resilience4j** | Retry with backoff, circuit breaker |
| Libraries | **Datafaker**, **fastexcel-reader** | Vietnamese fake data; streaming Excel read |
| Load test + callback client | **k6** | Spike tests; the same scripts act as the `EmulatingCallbackClient` |
| Run | **Docker Compose** | One machine, one command |

### 2.1. Inbox pattern in Postgres

The inbox is **a table in cdms-db**, not a separate broker: if Postgres is down CDMS cannot write anything anyway, so
no extra component can lose or block events. Every source writes each product as one `change_event` row before it is
processed ([critical flows §2](02-critical-flows.md#2-inbox-pattern-stored-in-postgres)).

| Point | How |
| --- | --- |
| Writing to the inbox | `INSERT … ON CONFLICT (source, source_event_id) DO NOTHING`, batched for poll / Excel |
| Worker | Takes `PENDING` batches ordered by `id` with `FOR UPDATE SKIP LOCKED`, several threads; continues after a restart |
| Order | `change_event.id`: the later event is newer |
| Unfinished work | An unfinished poll run / Excel file is taken over through an advisory lock, also with several instances |

### 2.2. Poll triggered by an external cron job

CDMS keeps no schedule; it exposes an API that runs one poll ([CF‑1](02-critical-flows.md#cf-1), [FR‑12](01-concept.md#fr-12)).

| Environment | Who calls | Where the schedule lives |
| --- | --- | --- |
| docker compose | Container `poll-cron` (`crond` + `curl`) | Env `POLL_CRON` |
| Kubernetes | `CronJob`, `concurrencyPolicy: Forbid` | `spec.schedule` |

| Method | Path | Does | Errors |
| --- | --- | --- | --- |
| POST | `/api/v1/jobs` body `{"source": "POLL"}` | Starts a background poll job, returns `202` + `jobId` | `409` if the previous run is still going; `400` if `source` is not a pull source |
| GET | `/api/v1/jobs?source=&status=&limit=20` | Job history across sources | — |
| GET | `/api/v1/jobs/{jobId}` | Status, item counts, `delivery_count`, errors | `404` |

The webhook and the Excel upload also return a `jobId`, readable through the same API.

| Situation | Handling |
| --- | --- |
| Previous run not finished | `pg_try_advisory_lock` held for the whole run; not acquired → `409` |
| Instance dies mid-run | The lock is released; the next run marks the old `RUNNING` job `FAILED` |
| Cron fires while CDMS is down | One run is missed; the next run scans the whole catalog again |

## 3. Modules

| Module | Kind | Contains |
| --- | --- | --- |
| `impl/services/cdms-service` | Spring Boot app | Poller, webhook, upload, core, read API, Flyway |
| `impl/services/vietful-emulator` | Spring Boot app, in memory | Products API, Datafaker with a fixed seed, change generation, fault switch |
| `impl/load-test/` | k6 scripts + SQL | Callback client (steady rate, duplicates, spike), invariant checks; not a Gradle module |

Each service follows a hexagonal layout: `domain`, `application` (ports and services), `infrastructure` (inbound
and outbound adapters).

## References

- [Outbox, Inbox patterns and delivery guarantees explained](https://event-driven.io/en/outbox_inbox_patterns_and_delivery_guarantees_explained/) — event-driven.io
- [Pattern: Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html) — microservices.io
- [PostgreSQL: `SELECT … FOR UPDATE SKIP LOCKED`](https://www.postgresql.org/docs/current/sql-select.html#SQL-FOR-UPDATE-SHARE)
- [PostgreSQL: advisory locks](https://www.postgresql.org/docs/current/explicit-locking.html#ADVISORY-LOCKS)
