# CDMS — Change Data Management Service

Prototype of a service that captures **only new or changed product data** from an inventory system into PostgreSQL,
through three intake mechanisms running concurrently, storing every change **exactly once** and staying correct when
components fail.

## Goal

- Emulate the Vietful Inventory [Products API](https://ext.stg.vnfai.com/doc/index.html#tag/Products) with faker data.
- Capture new and changed products through three mechanisms: scheduled polling, a CDC webhook, Excel upload.
- Store each change **exactly once** (no old, no duplicate data), even when a component fails.
- Run on a single machine with Docker Compose; tested with spike and concurrent load.

## Design documents

- [01 · Concept](design/01-concept.md) — problem, exactly-once rules (E1–E3), actors, functional / non-functional requirements, scope, assumptions
- [02 · Critical flows](design/02-critical-flows.md) — architecture, the five critical flows (poll, webhook, Excel, core, recovery), inbox pattern in Postgres
- [03 · Tech stack](design/03-tech-stack.md) — principles, stack, inbox and cron-triggered polling, modules
- [04 · Database design](design/04-database.md) — decisions, schema and ERD, core decision algorithm

![CDMS architecture](design/images/architecture.png)

## Status

| Part | State |
| --- | --- |
| Gradle multi-module skeleton, Dockerfile, Docker Compose | Done |
| `vietful-emulator`: Products API, faker catalog, change generation, fault injection | Done |
| `cdms-service`: inbox + change core, scheduled polling | Done |
| `cdms-service`: webhook, Excel upload | Designed ([design/](design/)), not implemented yet |
| k6 callback client, spike / concurrency / failure tests | Not started |

## Run

Requirements: Docker with Compose. A JDK is only needed to build outside Docker.

```bash
cd impl
docker compose up -d --build
```

| Service | URL | What |
| --- | --- | --- |
| `cdms-service` | http://localhost:8080 | CDMS (`/actuator/health`, `/swagger-ui/index.html`) |
| `vietful-emulator` | http://localhost:8081 | Emulated Vietful Products API (`/swagger-ui/index.html`) |
| `cdms-db` | `localhost:5432` | PostgreSQL 17 (`cdms` / `cdms`) |
