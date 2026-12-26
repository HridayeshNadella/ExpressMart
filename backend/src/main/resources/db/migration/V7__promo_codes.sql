-- The promo code an order was placed with, and how much it took off. "total" is what was left to pay.
ALTER TABLE orders ADD COLUMN promo_code VARCHAR(20);
ALTER TABLE orders ADD COLUMN discount DECIMAL(12, 2) NOT NULL DEFAULT 0.00;
