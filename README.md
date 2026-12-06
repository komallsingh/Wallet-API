# Wallet API

### A reliable, transaction-safe wallet service

A RESTful backend built with **Kotlin, Ktor, and PostgreSQL**, with caching and event-driven processing.

![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Ktor](https://img.shields.io/badge/Ktor-087CFA?style=for-the-badge&logo=ktor&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-DC382D?style=for-the-badge&logo=redis&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)

---

## Overview

Wallet API provides endpoints for creating wallets, retrieving balances, and performing credit and debit transactions.

It uses PostgreSQL transactions as the source of truth, Redis for caching, and Kafka for asynchronous event integration. Idempotency and database-level concurrency controls protect balance updates when requests are retried or processed simultaneously.

## Features

- Wallet creation and balance retrieval.
- Credit and debit operations with transaction history.
- Exact monetary arithmetic using `BigDecimal` and PostgreSQL `NUMERIC`.
- Redis cache-aside reads with database fallback.
- Kafka-based event integration using a transactional outbox and Debezium.
- Protobuf event contracts.
- Idempotent credit and debit requests.
- Atomic, pessimistic, and optimistic concurrency strategies.
- Unit, route, integration, and concurrency tests.

## Technology Stack

| Area | Technology |
|---|---|
| Language / Runtime | Kotlin, JDK 17 |
| HTTP API | Ktor |
| JSON | kotlinx.serialization |
| Database | PostgreSQL 16 |
| SQL / Migrations | Exposed where used, JDBC for transactional repository operations, HikariCP, Flyway |
| Cache | Redis 7, Lettuce |
| Messaging | Apache Kafka |
| Event Delivery | Transactional outbox and Debezium-based publishing |
| Serialization | Protocol Buffers (Protobuf) |
| Tests | JUnit 5, Ktor `testApplication`, integration tests |
| Local Infrastructure | Docker / Docker Compose |
| CI | Project CI workflow |

> Use the versions pinned in `build.gradle.kts` and the Compose files as the source of truth.

## Architecture

### 1. Request Path

```mermaid
flowchart TD
    A[HTTP request] --> B[Ktor route]
    B --> C[Request parsing and validation]
    C --> D[WalletService]
    D --> E[WalletRepository]
    E --> F[(PostgreSQL)]
    F --> G[Wallet response]
    D -. cache lookup / eviction .-> H[(Redis)]
    G --> I[HTTP response]
```

Routes handle transport concerns. Services coordinate application behavior. Repositories own database operations. PostgreSQL remains authoritative even when Redis is enabled.

### 2. Event Processing Path

```mermaid
flowchart TD
    A[Credit or debit request] --> B[PostgreSQL transaction]
    B --> C[Update wallet balance]
    B --> D[Insert wallet transaction]
    B --> E[Insert outbox event]
    C --> F[Commit transaction]
    D --> F
    E --> F
    F --> G[Debezium outbox capture]
    G --> H[Kafka topic: wallet-events]
    H --> I[Consumer application]
    I --> J{Event ID already processed?}
    J -- Yes --> K[Skip duplicate]
    J -- No --> L[Record processed event]
    L --> M[Handle event]
```

The wallet update, ledger entry, and outbox row belong to one database transaction.

This avoids the dual-write failure where the balance commits but event publication does not, or an event is published for a rolled-back balance change.

### 3. Main Data Relationships

```mermaid
erDiagram
    WALLETS ||--o{ WALLET_TRANSACTIONS : has
    WALLETS ||--o{ IDEMPOTENCY_RECORDS : scopes
    WALLETS ||--o{ OUTBOX_EVENTS : emits

    PROCESSED_EVENTS {
        varchar event_id PK
        timestamptz processed_at
    }

    WALLETS {
        varchar id PK
        varchar owner_id
        numeric balance
        bigint version
    }

    WALLET_TRANSACTIONS {
        uuid id PK
        varchar wallet_id FK
        numeric amount
        varchar type
    }

    IDEMPOTENCY_RECORDS {
        varchar wallet_id PK
        varchar idempotency_key PK
        varchar request_hash
        numeric response_balance
    }

    OUTBOX_EVENTS {
        varchar id PK
        varchar event_type
        varchar wallet_id
        text payload
        varchar status
    }
```

The diagram is conceptual. Consult the Flyway migrations for the exact schema and constraints.

## Design Decisions

| Decision | Reason |
|---|---|
| `BigDecimal` in Kotlin and `NUMERIC` in PostgreSQL | Avoid floating-point money errors. |
| PostgreSQL as the authoritative data source | Cache loss or Redis outage must not lose wallet balances. |
| Redis cache-aside with TTL | Provides fast reads while allowing cache expiry and database fallback. |
| Cache eviction after writes | The next read refills the cache from committed database state. |
| Wallet ID as Kafka key | Preserves partition affinity and ordering for one wallet. |
| Transactional outbox | Keeps the state change and event record atomic. |
| Event ID deduplication | Allows consumers to safely handle redelivery. |
| Idempotency key + request hash | Retries do not repeat operations; changed payloads under the same key conflict. |
| Database row locking / atomic SQL / version checks | Maintains correctness across threads and multiple application instances. |
| Database constraints | Enforces important invariants even if application code has a bug. |
| Flyway versioned migrations | Provides reproducible schema changes; applied migrations should not be edited. |

## Reliability and Concurrency

The integration tests exercise the reliability-critical behavior:

- Repeating the same credit with the same idempotency key does not apply the credit twice.
- Reusing the same key with a different amount returns a conflict.
- Concurrent identical requests result in one effective credit.
- Concurrent debits cannot overdraw the wallet.
- Atomic, pessimistic, and optimistic debit strategies are exercised separately.
- The database rejects a negative balance.
- Duplicate event IDs are rejected or ignored by the consumer's deduplication mechanism.

The test suite passing is evidence for the scenarios it covers. It does not, by itself, prove production readiness, distributed deployment behavior, or a particular coverage percentage.

## Getting Started

### Prerequisites

- JDK 17
- IntelliJ IDEA
- Docker Desktop
- Git
- PostgreSQL client or GUI (optional)
- Postman (optional, for manual API checks)

### 1. Start Dependencies

Use the repository's Compose files and configured service names.

The development setup used during implementation includes:

| Service | Container | Host Port |
|---|---|---|
| PostgreSQL | `nnomm-postgres` | `5433` |
| Redis | `wallet-redis` | `6379` |
| Kafka | `wallet-kafka` | `29092` |

Start the relevant Compose stack from the project root:

```powershell
docker compose up -d
```

If Kafka is defined in a separate Compose file in this repository, start it with that file too:

```powershell
docker compose -f docker-compose.kafka.yml up -d
```

Check the actual file names and port mappings in the repository before running these commands.

### 2. Configure Environment

Use the project's environment variables or local defaults. Never commit real credentials.

The local PostgreSQL configuration used during development was:

| Configuration | Value |
|---|---|
| JDBC URL | `jdbc:postgresql://localhost:5433/postgres` |
| User | `postgres` |
| Password | `dev` |

These are development-only values. Change them to match your local setup.

### 3. Run the Application

```powershell
.\gradlew.bat run
```

If the project uses a different Gradle application task or requires environment variables, follow the current `build.gradle.kts` and application configuration.

## Running Tests

Run all tests from the project root:

```powershell
.\gradlew.bat clean test
```

The integration tests use the configured PostgreSQL instance. Kafka-related tests may also require the local Kafka service, depending on the test configuration.

## API Overview

### Available Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/wallets` | Create a wallet |
| `GET` | `/wallets/{id}` | Read wallet details and balance |
| `POST` | `/wallets/{id}/credit` | Credit a wallet |
| `POST` | `/wallets/{id}/debit` | Debit a wallet |

### Idempotency

Credit and debit requests use the `Idempotency-Key` header to make retries safe.

- Repeating a request with the same key and payload does not repeat the operation.
- Reusing a key with a different request payload is treated as a conflict.

### HTTP Status Codes

| Status | Meaning |
|---|---|
| `200` | Successful read or balance operation |
| `201` | Wallet created |
| `400` | Invalid request or amount |
| `404` | Wallet not found |
| `409` | Insufficient funds or idempotency-key conflict |
| `500` | Unexpected server error |

Request and response fields are defined by the route DTOs.

---

## Project Notes

- PostgreSQL is the source of truth for wallet balances.
- Redis is an optimization layer and can fall back to PostgreSQL.
- Kafka event delivery uses the transactional outbox pattern.
- Consumers use event ID deduplication to handle duplicate deliveries.
- Database constraints and transaction boundaries protect wallet consistency.

