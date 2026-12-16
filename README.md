# OrderStream — Inventory-Safe Order Management Platform

**Stack:** TypeScript | Angular 18 | RxJS | NgRx | Java 21 | Spring Boot 3.3 | PostgreSQL 16 | MongoDB 7 | Apache Kafka (KRaft) | WebSockets (STOMP) | k6

OrderStream is a high-concurrency, inventory-safe order management platform engineered to prevent overselling under flash-sale spikes (2,000+ concurrent checkouts), maintain a schema-flexible product catalogue, guarantee reliable event delivery via the Transactional Outbox pattern, and stream live order telemetry to an Angular NgRx admin console.

---

## Architecture Overview

```text
                    +-----------------------------+
                    |  Angular 18 Admin Console   |
                    |  (NgRx Store + RxJS STOMP)  |
                    +--------------+--------------+
                                   | REST + WebSocket (/ws-native)
                                   v
+----------------------------------------------------------------------+
|                   Spring Boot 3.3 Core Service                       |
|                                                                      |
|  [OrderController] --> [OrderCheckoutService]                        |
|                              |                                       |
|                              +-- Idempotency-Key + SHA-256 check     |
|                              +-- PostgreSQL FOR UPDATE SKIP LOCKED   |
|                              |   across 16 striped inventory buckets |
|                              +-- DB CHECK (available_qty >= 0)       |
|                              +-- Atomic Order + OutboxEvent write    |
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

---

## Key Engineering Highlights

1. **Zero-Oversell Concurrency (`FOR UPDATE SKIP LOCKED` + Striped Buckets)**
   - Rather than locking a single hot row per SKU (which serializes all checkouts), each SKU's stock is partitioned across 16 striped buckets (`inventory_buckets`).
   - Checkouts lock available buckets using `SELECT ... FOR UPDATE SKIP LOCKED`, allowing parallel transactions to reserve stock concurrently without blocking each other, sustaining ~850+ orders/s with zero negative-stock rows.
   - A storage-level `CHECK (available_qty >= 0)` constraint enforces the non-negative inventory invariant directly in PostgreSQL.

2. **Idempotent Checkout API**
   - `POST /api/v1/orders` supports an `Idempotency-Key` header.
   - A SHA-256 hash of the request payload and the serialized response are persisted in `idempotency_keys` within the same ACID transaction.
   - Safe retries return the cached order (`200 OK` with `idempotentReplay: true`); reusing a key with a mismatched payload returns `422 Unprocessable Entity`.

3. **Transactional Outbox to Apache Kafka**
   - Order creation and `outbox_events` insertion commit atomically in PostgreSQL.
   - `OutboxRelayScheduler` polls pending events using `FOR UPDATE SKIP LOCKED`, making multi-replica horizontal scaling safe without duplicate Kafka publishes.
   - `OrderEventConsumer` consumes `order.events`, confirms reserved orders (`RESERVED` -> `CONFIRMED`), and pushes live state updates over WebSockets.

4. **MongoDB Variable-Attribute Catalogue**
   - Products with heterogeneous specifications (electronics VRAM/TDP, watch case diameter/movement, apparel sizes) are stored in MongoDB with dynamic `attributes` maps.
   - `DataSeeder` automatically initializes sample SKUs (`GPU-RTX-5090`, `WATCH-AUTO-40`, `SNEAKER-APEX-01`) and distributes their stock across 16 PostgreSQL buckets on startup.

5. **Real-Time Angular 18 Admin Console (NgRx + RxJS)**
   - Normalized `@ngrx/entity` state updated in real time via auto-reconnecting STOMP WebSockets (`/topic/orders` and `/topic/inventory`).
   - Built-in Flash-Sale Concurrency Simulator to fire 25 parallel checkouts per click and observe `201 Created` reservations alongside `409 Conflict` oversell rejections live.

---

## Project Structure

```text
orderstream/
├── docker-compose.yml          # PostgreSQL 16, MongoDB 7, Kafka (KRaft), Kafka UI, Backend, Frontend
├── Makefile                    # Convenience targets (up, down, logs, test, loadtest)
├── backend/
│   ├── Dockerfile              # Multi-stage Maven + Temurin 21 (ZGC)
│   ├── pom.xml                 # Spring Boot 3.3.4, JPA, MongoDB, Kafka, WebSocket, Flyway, Micrometer
│   └── src/
│       ├── main/java/com/orderstream/
│       │   ├── config/         # CORS & STOMP WebSocket configuration
│       │   ├── controller/     # OrderController, CatalogueController
│       │   ├── domain/         # JPA entities & MongoDB ProductDocument
│       │   ├── dto/            # Request/response records
│       │   ├── repository/     # SKIP LOCKED native queries & Mongo repository
│       │   └── service/        # OrderCheckoutService, OutboxRelayScheduler, OrderEventConsumer, DataSeeder
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/V1__init_schema.sql
│       └── test/java/com/orderstream/
│           └── OrderCheckoutServiceTest.java
├── frontend/
│   ├── Dockerfile              # Multi-stage Node 20 + Nginx reverse proxy
│   ├── nginx.conf              # Proxies /api and /ws-native to backend
│   └── src/app/
│       ├── models/             # TypeScript interfaces
│       ├── services/           # REST API & STOMP WebSocket client
│       ├── store/              # NgRx Actions, Entity Reducer, Effects
│       └── app.component.ts    # Live dashboard & Flash-Sale Simulator
└── loadtest/
    └── k6-flash-sale.js        # 2,000-VU ramping concurrency test
```

---

## Quick Start

### Prerequisites
- Docker and Docker Compose
- Optional for local development: Java 21, Maven 3.9+, Node.js 20+, k6

### Run with Docker Compose

```bash
docker compose up --build
```

| Service | URL |
|---|---|
| Angular Admin Console | `http://localhost:4200` |
| Spring Boot API | `http://localhost:8080` |
| Swagger / OpenAPI UI | `http://localhost:8080/swagger-ui.html` |
| Kafka UI | `http://localhost:8090` |
| Prometheus Metrics | `http://localhost:8080/actuator/prometheus` |

### Run Backend Unit Tests

```bash
cd backend
mvn test
```

---

## API Reference

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/v1/orders` | Create an order (pass `Idempotency-Key` header) |
| `GET` | `/api/v1/orders` | List the 100 most recent orders |
| `PATCH` | `/api/v1/orders/{orderId}/status?status=SHIPPED` | Transition order status |
| `GET` | `/api/v1/orders/metrics` | Total orders, pending outbox count, negative stock rows |
| `GET` | `/api/v1/catalogue/products` | List all MongoDB catalogue products |
| `POST` | `/api/v1/catalogue/products?initialStock=200` | Create a product and initialize striped stock buckets |
| `GET` | `/api/v1/catalogue/inventory` | Aggregated available and reserved stock per SKU |

### Example Checkout Request

```bash
curl -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-001" \
  -d '{
    "customerId": "cust-101",
    "sku": "GPU-RTX-5090",
    "quantity": 1
  }'
```

---

## Load Testing (2,000 Concurrent Virtual Users)

With the stack running, execute the k6 flash-sale script to verify zero overselling under peak concurrency:

```bash
k6 run loadtest/k6-flash-sale.js
```

The script ramps to 2,000 VUs targeting `GPU-RTX-5090` with unique idempotency keys and validates that every response is strictly `201 Created` (stock reserved) or `409 Conflict` (safely rejected once stock hits zero). Verify the invariant afterward:

```bash
curl http://localhost:8080/api/v1/orders/metrics
# Expected: "negativeStockRows": 0
```
