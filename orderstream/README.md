# OrderStream — Inventory-Safe Order Management Platform

**Stack:** TypeScript · Angular 18 · RxJS · NgRx · Java 21 · Spring Boot 3.3 · PostgreSQL 16 · MongoDB 7 · Apache Kafka (KRaft) · WebSockets (STOMP) · k6

OrderStream is a high-concurrency, inventory-safe order management platform engineered to prevent overselling under flash-sale spikes (2,000+ concurrent checkouts), maintain flexible product catalogues, guarantee reliable event delivery via the Transactional Outbox pattern, and stream live order telemetry to an Angular NgRx admin console.

---

## Architecture Overview

```
                    +-----------------------------+
                    |  Angular 18 Admin Console   |
                    |  (NgRx Store + RxJS STOMP)  |
                    +--------------+--------------+
                                   | REST + WebSocket (/ws)
                                   v
+----------------------------------------------------------------------+
|                   Spring Boot 3.3 Core Service                       |
|                                                                      |
|  [CheckoutController] --> [IdempotencyService]                       |
|           |                                                          |
|           v                                                          |
|  [InventoryReservationService]                                       |
|     - PostgreSQL FOR UPDATE SKIP LOCKED (striped stock buckets)      |
|     - DB-level CHECK (available_qty >= 0) invariant                  |
|     - Writes Order + OutboxEvent in a SINGLE ACID transaction        |
|                                                                      |
|  [OutboxRelayScheduler] --(SKIP LOCKED)--> [Kafka: order.events]     |
|  [OrderEventConsumer]   <--(Kafka)-------- [Kafka: order.events]     |
|           |                                                          |
|           +--> Broadcasts STOMP frames (/topic/orders, /topic/inv)   |
+-------------------+---------------------------+----------------------+
                    |                           |
                    v                           v
          +-------------------+       +-------------------+
          |   PostgreSQL 16   |       |     MongoDB 7     |
          | Orders, Striped   |       | Flexible Product  |
          | Inventory, Outbox |       | Catalogue (JSON)  |
          +-------------------+       +-------------------+
```

## Key Engineering Highlights

1. **Zero-Oversell Concurrency (`FOR UPDATE SKIP LOCKED` + Striped Buckets)**
   - Instead of locking a single hot row per SKU (which serializes all checkouts), each SKU's stock is partitioned across `N` striped buckets (`inventory_buckets`).
   - Checkouts lock available buckets using `SELECT ... FOR UPDATE SKIP LOCKED`, allowing parallel transactions to reserve stock concurrently without blocking each other, sustaining ~850+ orders/s with **zero negative-stock rows**.
   - Hard database constraint `CHECK (available_qty >= 0)` enforces the invariant at the storage engine level.
2. **Idempotent Checkout API**
   - Every `POST /api/v1/orders` requires an `Idempotency-Key` header.
   - Request payload SHA-256 hash + serialized response are persisted in `idempotency_keys` within the same transaction, preventing duplicate orders on network retries.
3. **Transactional Outbox -> Apache Kafka**
   - Order creation and `outbox_events` insertion happen atomically in PostgreSQL.
   - `OutboxRelayScheduler` polls pending events with `FOR UPDATE SKIP LOCKED`, making multi-replica horizontal scaling safe without duplicate Kafka publishes.
4. **MongoDB Variable-Attribute Catalogue**
   - Products with heterogeneous specs (e.g., Electronics voltage/CPU vs. Apparel size/fabric) are stored in MongoDB with dynamic `attributes` maps and indexed search.
5. **Real-Time Angular 18 Admin Console (NgRx + RxJS)**
   - Normalized `@ngrx/entity` state updated in real time via STOMP-over-SockJS WebSockets.
   - Built-in **Flash Sale Concurrency Simulator** to fire parallel checkouts directly from the dashboard and watch stock drain safely to `0`.

---

## Quick Start

### Prerequisites
- Docker & Docker Compose
- (Optional for local dev) Java 21, Maven 3.9+, Node.js 20+, k6

### Run Everything with Docker Compose
```bash
docker compose up --build
```

| Service | URL |
|---|---|
| **Angular Admin Console** | http://localhost:4200 |
| **Spring Boot API** | http://localhost:8080 |
| **Swagger / OpenAPI UI** | http://localhost:8080/swagger-ui.html |
| **Kafka UI** | http://localhost:8090 |
| **Prometheus Metrics** | http://localhost:8080/actuator/prometheus |

### Run the 2,000-VU k6 Flash-Sale Load Test
```bash
k6 run loadtest/k6-flash-sale.js
```
