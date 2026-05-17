CREATE TABLE product_offerings (
    id    TEXT PRIMARY KEY,
    name  TEXT NOT NULL,
    price NUMERIC(10, 2) NOT NULL
);

INSERT INTO product_offerings (id, name, price) VALUES
    ('po-1', 'Basic Plan',    9.99),
    ('po-2', 'Standard Plan', 29.99),
    ('po-3', 'Premium Plan',  99.99);
