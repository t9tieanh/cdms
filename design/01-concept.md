# 01 · Concept — requirements and scope

## 1. Problem

Products of a seller on Vietful change all the time. CDMS collects those changes from **three sources running
concurrently** (polling Vietful, a webhook, Excel upload) and **stores only real changes, exactly once**, even when a
component dies mid-way.

### 1.1. Exactly-once

> CDMS only stores new data into the database. No old data, no duplicated data are allowed.

| Rule | Meaning for one product (`productId`) | Decision | Check after every test |
| --- | --- | --- | --- |
| <a id="e1"></a>**E1 · Only new** | Store when the product is new, or its content hash differs from the latest version | `STORED` | Every change a source produced has a version (nothing lost) |
| <a id="e2"></a>**E2 · No old** | An event that reached the inbox **before** the event behind the latest version is dropped, even with different content ([A‑04](#a-04)) | `SKIPPED_STALE` | 0 versions whose `change_event_id` is lower than the previous version's |
| <a id="e3"></a>**E3 · No duplicate** | The same content arriving again, from any source, creates no new version | `SKIPPED_DUPLICATE` | 0 consecutive versions with the same content hash |

E1–E3 must hold when all three sources touch the same product at once, under spike load, and when a component dies.

## 2. Actors

| Actor | Role |
| --- | --- |
| Vietful emulator | Keeps an in-memory product catalog (Datafaker, fixed seed), generates changes, serves the Products API |
| Callback client | k6 script acting as the `EmulatingCallbackClient`: takes products from the emulator, modifies them and pushes them to the webhook; retries, duplicates, spikes |
| REST client | Uploads `.xlsx` files (script / Postman) |
| CDMS | Receives the three sources, detects changes, stores them exactly once |
| Change database | PostgreSQL holding the version history |

## 3. Glossary

| Term | Meaning |
| --- | --- |
| Product key | `productId` (assigned by Vietful), required from every source; `sku` and `partnerSKU` are plain attributes |
| Snapshot | The content of one product at one point in time, shaped like Vietful's `ProductDto` |
| Content hash | SHA-256 of the normalised snapshot, used to compare same / different |
| Inbox | Inbox pattern **stored in Postgres** (table `change_event`, no external broker): every source writes here durably before processing; the increasing id is the arrival order |
| Product version | One history row, created when a snapshot differs from the latest and arrived after it |
| Decision | `STORED` / `SKIPPED_DUPLICATE` / `SKIPPED_STALE` |

## 4. Functional requirements

| ID | Requirement |
| --- | --- |
| <a id="fr-01"></a>FR‑01 | The emulator serves `GET /api/v1/Products` (paged by `PageIndex`, `PageSize`) in the shape of the Vietful swagger; only the endpoints the test needs |
| <a id="fr-02"></a>FR‑02 | The emulator generates Vietnamese faker data and changes it on a configurable schedule (create, update, deactivate). In memory with a fixed seed, so a restart rebuilds the same base catalog |
| <a id="fr-03"></a>FR‑03 | CDMS polls the emulator, reads every page and feeds each product into the core |
| <a id="fr-04"></a>FR‑04 | CDMS exposes a webhook that receives JSON change events (one or more products) |
| <a id="fr-05"></a>FR‑05 | The k6 callback client pushes events at a configurable rate, retries without a 2xx, and can send duplicates |
| <a id="fr-06"></a>FR‑06 | CDMS accepts an `.xlsx` upload, reads it row by row and reports rows stored / skipped / invalid with reasons |
| <a id="fr-07"></a>FR‑07 | One core for all three sources: normalise → compare with the latest → store a new version or skip |
| <a id="fr-08"></a>FR‑08 | Append-only history: each version records `source`, `sourceEventId`, `contentHash`, `version` and the time stored |
| <a id="fr-09"></a>FR‑09 | Read API: latest product, version history, decision counts per source |
| <a id="fr-10"></a>FR‑10 | Configuration through env: Vietful URL / timeouts, page size, retries, enabling each source, file limits |
| <a id="fr-11"></a>FR‑11 | Everything runs with `docker compose up` on one machine |
| <a id="fr-12"></a>FR‑12 | An API that runs one poll, called by an external cron job, plus a job history API; never overlaps, even with several instances |

## 5. Non-functional requirements

| ID | Requirement | How it is verified |
| --- | --- | --- |
| <a id="nfr-01"></a>NFR‑01 Exactly‑once | [E1](#e1), [E2](#e2), [E3](#e3) ([§1.1](#11-exactly-once)) hold | The checks in [§1.1](#11-exactly-once) after every test |
| <a id="nfr-02"></a>NFR‑02 Failure tolerance | Correct when CDMS, Vietful, Postgres or the whole machine dies mid-way | Kill / restart during load; [NFR‑01](#nfr-01) still holds |
| <a id="nfr-03"></a>NFR‑03 Concurrency | Three sources in parallel on the same products | The same `productId` from three sources within one second; [NFR‑01](#nfr-01) holds |
| <a id="nfr-04"></a>NFR‑04 Spike | 10,000 webhook events in ~1 minute (30% duplicates); a 50,000-row Excel file | k6 report (throughput, p95, error rate) + [NFR‑01](#nfr-01) |
| <a id="nfr-05"></a>NFR‑05 One machine | Every component in compose, data in a named volume | Data survives `docker compose down && up` |
| <a id="nfr-06"></a>NFR‑06 Observability | One log line per decision, health checks, decision metrics | One product can be traced through the logs |
| <a id="nfr-07"></a>NFR‑07 Reproducible | Test data generated by scripts | Runs on a clean clone |

## 6. Out of scope

| Not done | Why |
| --- | --- |
| Calling the real Vietful / OAuth2 | No credentials; the task asks for an emulator |
| Other Vietful entities (orders, inbound, warehouses) | The task focuses on Products |
| Inventory tracking | Possible extension |
| Hard delete of products | Vietful only activates / deactivates; `isActive` is an ordinary field |
| UI | Demo through Postman, DB queries and logs |
| HA / Kubernetes | The task targets one machine; the design stays safe with several instances |
| User authentication | Not in the task; webhook HMAC is optional |
| Pushing changes downstream | The task only asks to store them |

## 7. Assumptions where the task is open

| ID | Question | Decision | Why |
| --- | --- | --- | --- |
| <a id="a-01"></a>A‑01 | Do the three sources run at the same time? | Yes; each can be switched off by env | "concurrent data processing mechanisms" |
| <a id="a-02"></a>A‑02 | Product key | `productId` | Assigned by Vietful and never changes. `partnerSKU` can be changed (`update-partner-sku`, `swap-partner-sku`) and is unique only within one partner. Webhook and Excel must send `productId` |
| <a id="a-03"></a>A‑03 | What is a change | Content hash differs from the latest | The Vietful API has no `updatedAt` / `version` |
| <a id="a-04"></a>A‑04 | Which source wins on conflict | The event that **reached the inbox later** is the newest, whatever the source | No source has a trustworthy version; inbox order is deterministic and replayable |
| <a id="a-05"></a>A‑05 | Source timestamp | Stored for reference only, never used for ordering | Polling has no source timestamp |
| <a id="a-06"></a>A‑06 | Webhook payload | Own definition following the Vietful webhook envelope: `id`, `timestamp`, `event`, `products[]`; optional HMAC | Vietful has no product webhook event |
| <a id="a-07"></a>A‑07 | Excel format | Sheet `products`, header on row 1, columns from `ProductDto` | The task gives no format |
| <a id="a-08"></a>A‑08 | What is stored | Append-only `product_version` + `product_latest` | History is needed for the demo |
| <a id="a-09"></a>A‑09 | A source re-sends old data | `SKIPPED_STALE` | "No old data" |
| <a id="a-10"></a>A‑10 | Scope of exactly-once | At the data level in the DB: a source may deliver many times, the DB holds one version | Exactly-once delivery over a network is impossible |

## References

- [Outbox, Inbox patterns and delivery guarantees explained](https://event-driven.io/en/outbox_inbox_patterns_and_delivery_guarantees_explained/) — event-driven.io
- [Pattern: Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html) — microservices.io
- [PostgreSQL: `SELECT … FOR UPDATE SKIP LOCKED`](https://www.postgresql.org/docs/current/sql-select.html#SQL-FOR-UPDATE-SHARE)
- [PostgreSQL: advisory locks](https://www.postgresql.org/docs/current/explicit-locking.html#ADVISORY-LOCKS)
