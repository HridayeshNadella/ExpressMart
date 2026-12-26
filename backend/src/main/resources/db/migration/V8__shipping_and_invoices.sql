-- When the order moved on. Empty until then.
ALTER TABLE orders ADD COLUMN shipped_at DATETIME(6);
ALTER TABLE orders ADD COLUMN delivered_at DATETIME(6);
UPDATE orders SET shipped_at = created_at WHERE status IN ('SHIPPED', 'DELIVERED');
UPDATE orders SET delivered_at = created_at WHERE status = 'DELIVERED';
-- The shipping job looks for orders by status every few seconds.
CREATE INDEX ix_orders_status ON orders (status);

CREATE TABLE invoices (
    order_id BIGINT     NOT NULL PRIMARY KEY,
    pdf      MEDIUMBLOB NOT NULL,
    CONSTRAINT fk_invoices_order FOREIGN KEY (order_id) REFERENCES orders (id)
);
