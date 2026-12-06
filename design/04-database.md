# 04 · Database design

## 1. Decisions

| ID | Decision | Why |
| --- | --- | --- |
| <a id="d-1"></a>D‑1 | **One Postgres, `cdms-db`**, owned by CDMS; the emulator is in memory and k6 stores nothing | Fewer containers; killing `cdms-db` does not affect the emulator |
| <a id="d-2"></a>D‑2 | **Inbox pattern in Postgres**: every source writes to `change_event` first, a worker processes it later | As durable as the main data; no broker that can die; one processing path for [E1–E3](01-concept.md#11-exactly-once) |
| <a id="d-3"></a>D‑3 | `UNIQUE (source, source_event_id)` on `change_event` | Duplicates are stopped at the door ([E3](01-concept.md#e3)) |
| <a id="d-4"></a>D‑4 | The core runs **one transaction per event**, locked per product with `pg_advisory_xact_lock(1, productId)` | Two workers can never write the same `productId` at once ([E2](01-concept.md#e2), [E3](01-concept.md#e3) under concurrency) |
| <a id="d-5"></a>D‑5 | Append-only `product_version` + `product_latest` for comparison | History for the demo; comparing with the latest is O(1) |
| <a id="d-6"></a>D‑6 | Order = `change_event.id`; `product_latest.last_event_id` keeps the highest event id that stored or confirmed the latest content | Implements [A‑04](01-concept.md#a-04): the later arrival is the newest, also after a duplicate |
| <a id="d-7"></a>D‑7 | Snapshot as `jsonb` + `content_hash char(64)` | Hash to compare, jsonb to read |
| <a id="d-8"></a>D‑8 | No configuration tables | Configuration through env; the poll schedule lives in the external cron job |
| <a id="d-9"></a>D‑9 | **One `intake_job` table for every source**; source-specific data in `metadata jsonb` | A new source needs no new table and no migration |

## 2. Schema `cdms`

![ERD cdms-db](images/erd-cdms-db.png)

| Table | Role | Main constraints |
| --- | --- | --- |
| `change_event` | **Inbox**: every snapshot from every source, durable before processing | `UNIQUE (source, source_event_id)` |
| `product_latest` | The latest version of each product, used for comparison | PK `product_id`; updated only by the core |
| `product_version` | Change history, the data the task is judged on | `UNIQUE (product_id, version)`, `UNIQUE (change_event_id)` |
| `intake_job` | Each incoming batch (poll run, webhook event, Excel file): status, item counts, errors | `UNIQUE (source, external_ref)`: a re-delivery only increments `delivery_count` |

### `intake_job` and `source_event_id` per source

| `source` | `external_ref` | `status` | `delivery_count` | `source_event_id` |
| --- | --- | --- | --- | --- |
| `POLL` | UUID of the run | `RUNNING` → `SUCCEEDED` / `FAILED` | Always 1 | `<job.id>:<productId>:<content_hash>` |
| `WEBHOOK` | Event `id` | `SUCCEEDED` at once, in the same transaction as the inbox | +1 per re-send | `<event.id>:<productId>` |
| `EXCEL` | SHA-256 of the file | `RECEIVED` → `RUNNING` → `SUCCEEDED` / `FAILED` | +1 per re-upload | `<file_sha256>:<row>` |

- Invalid items are counted in `items_invalid`; the first N errors are kept in `errors` (`[{"item": 12, "error": "…"}]`).
- The Excel file is kept in `payload` so it can be parsed again after a crash.
- Requests rejected before a job exists (bad HMAC, broken JSON) are only logged and counted in metrics.

## 3. Core algorithm (one transaction per event)

The core is [CF‑4](02-critical-flows.md#cf-4); each case below must keep [E1–E3](01-concept.md#11-exactly-once).

![Core decision](images/core-decision.png)

| ID | Situation | Result | Why |
| --- | --- | --- | --- |
| <a id="e-1"></a>E‑1 | Webhook and poll, same content, same moment | One `STORED`, one `SKIPPED_DUPLICATE` | The advisory lock serialises them |
| <a id="e-2"></a>E‑2 | Event id=10 processed after event id=12, same `productId`, different content | id=10 → `SKIPPED_STALE` | Event 12 arrived later, so it is the latest |
| <a id="e-3"></a>E‑3 | A product really changes A → B → A | 3 versions | Only compared with the latest |
| <a id="e-4"></a>E‑4 | Webhook and Excel in the same second, different content | The event written to the inbox later wins | Ids are never equal |
| <a id="e-5"></a>E‑5 | A worker dies mid-transaction | Rollback; the event stays `PENDING`; another worker retries it | No half-written state |
| <a id="e-6"></a>E‑6 | `cdms-db` dies while writing | Nothing committed; the webhook got no 2xx, so the client retries | [D‑2](#d-2), [D‑3](#d-3) |
| <a id="e-7"></a>E‑7 | Unexpected error | `attempts + 1`, `next_attempt_at` pushed back; over the limit → `FAILED` | The queue never gets stuck |
| <a id="e-8"></a>E‑8 | An old Excel file uploaded after a newer webhook | The file is the newest → `STORED` | Arrival order is trusted, not the source's own clock ([A‑04](01-concept.md#a-04)) |

Polling only sees the state at poll time; changes between two polls are invisible. This is a limit of polling, not of
the core.

## References

- [Outbox, Inbox patterns and delivery guarantees explained](https://event-driven.io/en/outbox_inbox_patterns_and_delivery_guarantees_explained/) — event-driven.io
- [Pattern: Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html) — microservices.io
- [PostgreSQL: `SELECT … FOR UPDATE SKIP LOCKED`](https://www.postgresql.org/docs/current/sql-select.html#SQL-FOR-UPDATE-SHARE)
- [PostgreSQL: advisory locks](https://www.postgresql.org/docs/current/explicit-locking.html#ADVISORY-LOCKS)
