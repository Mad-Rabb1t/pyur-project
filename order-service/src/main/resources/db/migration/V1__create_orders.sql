CREATE TABLE orders (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    state        TEXT NOT NULL DEFAULT 'DRAFT',
    category     TEXT NOT NULL,
    customer_id  TEXT NOT NULL,
    site_id      TEXT NOT NULL,
    payment_type TEXT NOT NULL,
    iban         TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE order_items (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id             UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_offering_id  TEXT NOT NULL,
    quantity             INT  NOT NULL CHECK (quantity >= 1)
);
