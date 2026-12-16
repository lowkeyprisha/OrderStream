-- Striped Inventory Buckets for High-Concurrency FOR UPDATE SKIP LOCKED
CREATE TABLE inventory_buckets (
    id              BIGSERIAL PRIMARY KEY,
    sku             VARCHAR(64) NOT NULL,
    bucket_index    INT NOT NULL,
    available_qty   INT NOT NULL CHECK (available_qty >= 0),
    reserved_qty    INT NOT NULL DEFAULT 0 CHECK (reserved_qty >= 0),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (sku, bucket_index)
);

CREATE INDEX idx_inventory_buckets_sku_avail
    ON inventory_buckets (sku, available_qty)
    WHERE available_qty > 0;

-- Orders Table
CREATE TABLE orders (
    id                  UUID PRIMARY KEY,
    idempotency_key     VARCHAR(128) NOT NULL UNIQUE,
    customer_id         VARCHAR(64) NOT NULL,
    sku                 VARCHAR(64) NOT NULL,
    quantity            INT NOT NULL CHECK (quantity > 0),
    unit_price          NUMERIC(12, 2) NOT NULL,
    total_amount        NUMERIC(12, 2) NOT NULL,
    status              VARCHAR(32) NOT NULL,
    failure_reason      TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_orders_created_at ON orders (created_at DESC);
CREATE INDEX idx_orders_sku ON orders (sku);

-- Idempotency Keys Store
CREATE TABLE idempotency_keys (
    idempotency_key     VARCHAR(128) PRIMARY KEY,
    request_hash        VARCHAR(64) NOT NULL,
    response_status     INT NOT NULL,
    response_body       TEXT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at          TIMESTAMPTZ NOT NULL
);

-- Transactional Outbox Table
CREATE TABLE outbox_events (
    id                  UUID PRIMARY KEY,
    aggregate_type      VARCHAR(64) NOT NULL,
    aggregate_id        VARCHAR(64) NOT NULL,
    event_type          VARCHAR(64) NOT NULL,
    payload             TEXT NOT NULL,
    status              VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    retry_count         INT NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at        TIMESTAMPTZ
);

CREATE INDEX idx_outbox_pending
    ON outbox_events (created_at ASC)
    WHERE status = 'PENDING';
