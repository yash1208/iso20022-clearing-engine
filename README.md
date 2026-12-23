# Nexus ISO 20022 Cross-Border Payment Clearing Engine

[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot 4.x](https://img.shields.io/badge/Spring%20Boot-4.x-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![MySQL 8.4](https://img.shields.io/badge/MySQL-8.4-blue.svg)](https://www.mysql.com/)
[![Apache Kafka 3.9](https://img.shields.io/badge/Apache%20Kafka-3.9%20KRaft-black.svg)](https://kafka.apache.org/)
[![Debezium 3.0](https://img.shields.io/badge/Debezium-3.0%20CDC-green.svg)](https://debezium.io/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)

A resilient, event-driven cross-border payment clearing and settlement engine modeled after regional real-time payment rails (Singapore PayNow / FAST / Nexus). Built with **Spring Boot 4**, **Java 21 Virtual Threads**, **MySQL 8.4**, **Debezium 3.0 CDC**, **Apache Kafka 3.9**, and **Prowide ISO 20022** to guarantee transactional consistency, zero duplicate debits, and regulatory messaging compliance.

---

## Architecture Overview

```mermaid
flowchart TD
    Client([Client / API Gateway]) -->|POST JSON or pain.001 XML| Ingress[PaymentIngressService\nSpring Boot 4 + Virtual Threads]

    subgraph MySQL_ACID ["Single MySQL 8.4 InnoDB ACID Transaction"]
        Ingress -->|1. SHA-256 Deduplication| Idem[(idempotency_record)]
        Ingress -->|2. Persist Payment| Ledger[(payment_instruction)]
        Ingress -->|3. Insert Outbox Row| Outbox[(payment_outbox)]
    end

    Outbox -.->|MySQL Row-Level Binlog| Debezium[Debezium 3.0 MySQL Connector\nOutbox EventRouter SMT]
    Debezium -->|Route Payload| Kafka{{Kafka Topic: clearing.events}}

    subgraph Clearing_Worker ["ClearingWorkerConsumer (Manual Ack)"]
        Kafka --> Worker[Clearing Worker]
        Worker -->|Prowide Core| Pacs008[Build pacs.008.001.08 XML]
        Pacs008 -->|Interbank Rail| Pacs002[Generate pacs.002.001.10 Status]
        Pacs002 -->|Update Status: SETTLED / REJECTED| Ledger
    end
```

---

## Key Engineering Highlights

* **Transactional Outbox Pattern with Debezium CDC:** Eliminates dual-write hazards between MySQL and Kafka without database polling. Payment ledger records and `payment_outbox` rows commit in a single InnoDB ACID transaction; Debezium tails MySQL's binary log (`binlog_format=ROW`) and routes events directly to `clearing.events` using the `EventRouter` SMT.
* **Deterministic SHA-256 Idempotency:** Computes a SHA-256 fingerprint across `DebtorIBAN | CreditorIBAN | Amount | Currency | EndToEndId` and enforces uniqueness via MySQL primary key constraints, returning `409 Conflict` on retries and guaranteeing **0 duplicate debits**.
* **ISO 20022 Financial Messaging:** Uses Prowide ISO 20022 (`pw-iso20022`) to parse customer credit transfers (`pain.001.001.09`), build interbank clearing instructions (`pacs.008.001.08`), and generate payment status reports (`pacs.002.001.10`).
* **Java 21 Virtual Threads:** Enabled via `spring.threads.virtual.enabled=true` to handle high-concurrency JDBC and Kafka I/O efficiently.

---

## Quick Start (Docker Compose)

```bash
# 1. Build and start MySQL 8.4, Kafka 3.9, Debezium Connect 3.0, and the App
docker compose up --build -d

# 2. Register the Debezium MySQL Outbox Connector
curl -X POST http://localhost:8083/connectors \
  -H "Content-Type: application/json" \
  -d @debezium/mysql-outbox-connector.json

# 3. Verify connector is RUNNING
curl http://localhost:8083/connectors/mysql-payment-outbox-connector/status
```

---

## API Usage

```bash
# 1. Initiate a Cross-Border Payment
curl -X POST http://localhost:8081/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "endToEndId": "E2E-CDC-1001",
    "debtorIban": "SG98DBS0001001",
    "creditorIban": "IN12HDFC0002002",
    "amount": 15000.00,
    "currency": "SGD"
  }'

# 2. Retry the same payment (Returns 409 CONFLICT — zero duplicate debits)
curl -X POST http://localhost:8081/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "endToEndId": "E2E-CDC-1001",
    "debtorIban": "SG98DBS0001001",
    "creditorIban": "IN12HDFC0002002",
    "amount": 15000.00,
    "currency": "SGD"
  }'

# 3. Query Settled Payment Status & Generated pacs.008 XML
curl http://localhost:8081/api/v1/payments/<paymentId>
```