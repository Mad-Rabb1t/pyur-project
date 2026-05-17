CREATE TABLE idempotency_keys (
    key          TEXT PRIMARY KEY,
    payload_hash TEXT NOT NULL,
    order_id     UUID NOT NULL REFERENCES orders(id),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
