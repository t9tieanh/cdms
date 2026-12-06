# 02 · Critical flows

Five flows; if any of them is wrong, the system is wrong.

![CDMS architecture](images/architecture.png)

| ID | Flow | What must hold |
| --- | --- | --- |
| <a id="cf-1"></a>CF‑1 | **Poll**: a cron job calls `POST /api/v1/jobs` → read the emulator page by page → each product into the inbox | No page skipped; no overlapping runs; retry when the emulator fails |
| <a id="cf-2"></a>CF‑2 | **Webhook**: the client POSTs an event → write the inbox → answer 2xx | 2xx only after the write is durable; re-sending the same `id` creates no second version |
| <a id="cf-3"></a>CF‑3 | **Excel**: upload a file → read it row by row → inbox → report | A bad row does not spoil good rows; re-uploading the same file creates no duplicate version |
| <a id="cf-4"></a>CF‑4 | **Core**: take events from the inbox → compare with the latest (locked per `productId`) → `STORED` / `SKIPPED_*` | [E1](01-concept.md#e1), [E2](01-concept.md#e2), [E3](01-concept.md#e3) ([concept §1.1](01-concept.md#11-exactly-once)) under concurrency |
| <a id="cf-5"></a>CF‑5 | **Recovery**: a component dies and comes back | Unfinished work resumes; nothing lost, nothing duplicated |

## 1. Notes on the input data

| ID | Note | Consequence |
| --- | --- | --- |
| <a id="l-1"></a>L‑1 | The task does not say whether sources carry a version or timestamp | How "newer" is decided is our assumption, documented in the concept |
| <a id="l-2"></a>L‑2 | The Vietful Products API has no `updatedAt`, `version` or `ETag`, and no filter by modification time | [CF‑1](#cf-1) can only compare by content hash |
| <a id="l-3"></a>L‑3 | The webhook has no payload spec, but the task says the client "call CDC Webhook API and **push data**" and CDMS is "receiving **data** via webhook callbacks"; Vietful webhooks have no product event | [CF‑2](#cf-2) requests carry product data ([A‑06](01-concept.md#a-06)); not a signal-then-poll webhook |
| <a id="l-4"></a>L‑4 | Excel has no spec | [CF‑3](#cf-3) defines its own format ([A‑07](01-concept.md#a-07)) |
| <a id="l-5"></a>L‑5 | CDMS processes the whole Excel file itself; the REST client only sends it | Large files return a `jobId` at once; progress through the API |

## 2. Inbox pattern stored in Postgres

None of the sources writes to the product tables directly. Each product received becomes **one event** in the inbox
table `change_event`, which a worker processes afterwards ([CF‑4](#cf-4)).

The inbox is **a table in cdms-db, not Kafka / RabbitMQ**:

- As durable as the main data: once committed, an event survives a CDMS crash.
- No extra infrastructure: no broker that can die, lose its connection or drift from the DB.
- The result and the "processed" mark are written in **one transaction**.

![Inbox sequence](images/inbox-sequence.png)

| Rule | Content |
| --- | --- |
| Order | The later event (higher id) is newer; an event older than the latest → `SKIPPED_STALE` ([A‑04](01-concept.md#a-04)) |
| Acknowledging the source | 2xx / "received" only **after** the event is committed to the inbox |
| Duplicates at the door | `UNIQUE (source, source_event_id)`: retries, re-uploads and re-parses create no second event |
| Resuming after a crash | `PENDING` events stay in the DB and a worker picks them up; an unfinished `RUNNING` job is taken over by the next run |

## References

- [Outbox, Inbox patterns and delivery guarantees explained](https://event-driven.io/en/outbox_inbox_patterns_and_delivery_guarantees_explained/) — event-driven.io
- [Pattern: Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html) — microservices.io
- [PostgreSQL: `SELECT … FOR UPDATE SKIP LOCKED`](https://www.postgresql.org/docs/current/sql-select.html#SQL-FOR-UPDATE-SHARE)
- [PostgreSQL: advisory locks](https://www.postgresql.org/docs/current/explicit-locking.html#ADVISORY-LOCKS)
