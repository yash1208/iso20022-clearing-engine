# Knowledge Transfer (KT) Document: Resilient ISO 20022 Cross-Border Payment Clearing Engine

## 1. Purpose & Financial Domain Context

### 1.1 What This System Does
This service is an **event-driven cross-border payment clearing and settlement engine** modeled on regional real-time payment rails (such as Singapore's **PayNow / FAST** and cross-border **Nexus**).

In cross-border payments, networks drop, clients retry timed-out requests, and message brokers can become temporarily unreachable. This engine solves three core banking problems:
1. **Zero Duplicate Debits:** Identical payment retries are deterministically rejected before any ledger mutation occurs.
2. **Zero Lost Payments (No Dual-Write Bugs):** Database commits and Kafka event delivery are guaranteed to stay in sync using the **Transactional Outbox Pattern with Debezium CDC**.
3. **Regulatory Standards Compliance:** Translates customer payment instructions into global **ISO 20022** XML formats (`pain.001` $\to$ `pacs.008` $\to$ `pacs.002`).

---

## 2. System Architecture & Diagrams

### 2.1 High-Level Component Architecture

```mermaid
flowchart LR
    subgraph Ingress_Layer ["Control & Ingress Layer (Spring Boot 4 + Java 21 Virtual Threads)"]
        API[PaymentController\nREST JSON / pain.001 XML] --> SVC[PaymentIngressService\n@Transactional]
        SVC --> HASH[IdempotencyKeyGenerator\nSHA-256]
    end

    subgraph Persistence_Layer ["MySQL 8.4 (InnoDB + Row Binlog)"]
        SVC -->|1. PK Guard| IDEM[(idempotency_record)]
        SVC -->|2. Insert PENDING| PAY[(payment_instruction)]
        SVC -->|3. Insert Event| OUT[(payment_outbox)]
        OUT -.->|binlog_format=ROW| BINLOG[(MySQL Binary Log)]
    end

    subgraph CDC_Streaming ["CDC & Event Backbone"]
        BINLOG -->|Tail Binlog| DBZ[Debezium 3.0 Connect\nOutbox EventRouter SMT]
        DBZ -->|Publish paymentId| KAFKA{{Apache Kafka 3.9 KRaft\nTopic: clearing.events}}
    end

    subgraph Clearing_Layer ["Clearing & Settlement Worker"]
        KAFKA -->|Manual Ack| WORKER[ClearingWorkerConsumer]
        WORKER -->|Build XML| ISO[Iso20022MessageService\nProwide Core]
        ISO -->|pacs.008 / pacs.002| WORKER
        WORKER -->|Update SETTLED / REJECTED| PAY
    end
```

### 2.2 End-to-End Payment Sequence Flow

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant API as PaymentController
    participant Ingress as PaymentIngressService
    participant MySQL as MySQL 8.4 (InnoDB)
    participant Debezium as Debezium 3.0 (EventRouter)
    participant Kafka as Kafka (clearing.events)
    participant Worker as ClearingWorkerConsumer

    Client->>API: POST /api/v1/payments (or /pain001 XML)
    API->>Ingress: acceptPayment(request)
    Ingress->>Ingress: Compute SHA-256 Idempotency Key

    rect rgb(235, 245, 255)
        Note over Ingress,MySQL: Single Atomic ACID Transaction
        Ingress->>MySQL: INSERT idempotency_record (PK check)
        Ingress->>MySQL: INSERT payment_instruction (PENDING_CLEARING)
        Ingress->>MySQL: INSERT payment_outbox (PAYMENT_INITIATED)
        MySQL-->>Ingress: COMMIT OK
    end

    Ingress-->>API: Return paymentId
    API-->>Client: 202 Accepted (paymentId, PENDING_CLEARING)

    MySQL-->>Debezium: Stream INSERT row from MySQL Binlog
    Debezium->>Debezium: EventRouter SMT extracts payload & key
    Debezium->>Kafka: Produce message (key=paymentId, value=paymentId)

    Kafka->>Worker: Deliver paymentId (Manual Ack Mode)
    Worker->>MySQL: Load PaymentEntity (Check not already SETTLED)
    Worker->>Worker: Build pacs.008.001.08 XML via Prowide
    Worker->>Worker: Simulate Rail Clearing -> pacs.002.001.10 (ACSC / RJCT)
    Worker->>MySQL: UPDATE payment_instruction (SETTLED, pacs008_xml, pacs002_status)
    Worker->>Kafka: ack.acknowledge() (Commit offset ONLY after DB commit)
```

---

## 3. Deep Dive: How Each Component Works

### 3.1 Deterministic Idempotency (`IdempotencyKeyGenerator` & `idempotency_record`)
* **How it works:** Before touching the ledger, the service computes:
  $$\text{Key} = \text{SHA-256}(\text{DebtorIBAN} \mid \text{CreditorIBAN} \mid \text{NormalizedAmount} \mid \text{Currency} \mid \text{EndToEndId})$$
* **Why DB Primary Key matters:** Checking `existsById()` alone is not thread-safe under simultaneous requests. Because `idempotency_key` is a MySQL `PRIMARY KEY`, if 10 threads submit the exact same payment at the exact same millisecond, InnoDB allows **only 1** to insert and throws `DataIntegrityViolationException` for the other 9 (which `PaymentController` maps to HTTP `409 Conflict`).

### 3.2 Solving the Dual-Write Problem via Debezium CDC
* **The Problem:** If an app writes to MySQL and then calls `kafkaTemplate.send()`, a crash between those two lines leaves the payment stuck in MySQL forever without ever reaching Kafka.
* **The Solution:** `PaymentIngressService` **never talks to Kafka**. It writes both `payment_instruction` and `payment_outbox` in one local MySQL ACID transaction.
* **How Debezium Bridges the Gap:**
  * MySQL runs with `--log-bin=mysql-bin`, `--binlog-format=ROW`, and `--binlog-row-image=FULL`.
  * Debezium Connect reads the binlog asynchronously with zero polling load on MySQL tables.
  * The `io.debezium.transforms.outbox.EventRouter` Single Message Transform (SMT) strips Debezium's internal envelope, sets the Kafka message key to `aggregate_id` (`paymentId`), sets the value to `payload`, and routes it directly to the `clearing.events` topic.

### 3.3 Idempotent Consumer & Manual Offset Commit (`ClearingWorkerConsumer`)
* Debezium provides **at-least-once** delivery. If the worker crashes after updating MySQL but before committing the Kafka offset, Kafka will redeliver the same `paymentId`.
* **Defense:**
  1. `spring.kafka.consumer.enable-auto-commit=false` and `spring.kafka.listener.ack-mode=manual`.
  2. The consumer checks `if (payment.getStatus() == PaymentStatus.SETTLED)` and immediately acknowledges without re-processing.
  3. `ack.acknowledge()` is called **only after** the database update completes.

### 3.4 ISO 20022 Message Lifecycle (`Iso20022MessageService`)
* **`pain.001.001.09` (Customer Credit Transfer Initiation):** Inbound XML from a corporate or retail channel. Parsed via Prowide `MxPain00100109`.
* **`pacs.008.001.08` (FI-to-FI Customer Credit Transfer):** Interbank clearing instruction built via `MxPacs00800108` containing `GrpHdr` (Group Header) and `CdtTrfTxInf` (EndToEndId, Settlement Amount, Debtor/Creditor IBANs).
* **`pacs.002.001.10` (FI-to-FI Payment Status Report):** Clearing rail response built via `MxPacs00200110` returning `ACSC` (AcceptedSettlementCompleted) or `RJCT` (Rejected).

---

## 4. Interview Preparation: Key Questions & Answers

### Q1: Why use Debezium CDC instead of a scheduled `@Scheduled` database poller?
* **Answer:** A poller adds constant `SELECT` load to the primary database, introduces polling latency (e.g., 500ms–1000ms), and requires managing `published` flags and `FOR UPDATE SKIP LOCKED` queries. Debezium tails MySQL's append-only binary log (`binlog`) in near real-time (millisecond latency) with zero query overhead on the `payment_outbox` table.

### Q2: How do you guarantee a payment is never debited twice under network retries?
* **Answer:** Through **defense-in-depth idempotency**:
  1. **Ingress layer:** Deterministic SHA-256 key enforced by a MySQL `PRIMARY KEY` constraint on `idempotency_record` (and `UNIQUE` constraint on `end_to_end_id`).
  2. **Consumer layer:** `ClearingWorkerConsumer` checks the current `PaymentStatus` before processing and uses manual Kafka offset commits (`ack-mode=manual`).

### Q3: What happens if Kafka is down when a customer submits a payment?
* **Answer:** The customer's payment is still accepted (`202 Accepted`) and safely committed to MySQL (`payment_instruction` + `payment_outbox`). Debezium tracks its last processed binlog position (`connect_offsets`). As soon as Kafka recovers, Debezium resumes from that exact binlog offset and delivers all buffered events with **zero data loss**.

### Q4: Why enable Java 21 Virtual Threads (`spring.threads.virtual.enabled=true`) here?
* **Answer:** Payment clearing is **I/O-bound** (waiting on MySQL JDBC queries and downstream rail HTTP/network calls). Virtual Threads allow Tomcat and Spring to handle tens of thousands of concurrent blocking I/O requests on a small pool of OS carrier threads without thread-pool starvation.

---

## 5. Operational Troubleshooting Runbook

| Symptom | Root Cause | Resolution |
| :--- | :--- | :--- |
| Debezium connector fails with `Access denied` | Missing MySQL replication privileges | Run `mysql-init/01-debezium-grants.sql` (`REPLICATION SLAVE`, `REPLICATION CLIENT`). |
| Debezium fails with `Binlog is not enabled` | Local MySQL does not have row-level binlog enabled | Enable `log_bin=ON` and `binlog_format=ROW` in `my.cnf` / `my.ini` and restart MySQL. |
| Payments stay in `PENDING_CLEARING` | Connector not registered or `FAILED` | Check `GET http://localhost:8083/connectors/mysql-payment-outbox-connector/status` and register `debezium/mysql-outbox-connector.json`. |
| Port `3306` conflict when running Docker | Local MySQL is already bound to `3306` | `docker-compose.yml` maps Docker MySQL to host port `3307:3306` to avoid collisions. |