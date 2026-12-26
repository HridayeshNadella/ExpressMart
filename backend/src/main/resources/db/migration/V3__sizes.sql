-- Items already in a cart become size M; the shopper sees the size in the cart and can change it.
ALTER TABLE cart_items ADD COLUMN size VARCHAR(5) NOT NULL DEFAULT 'M';
ALTER TABLE cart_items ALTER COLUMN size DROP DEFAULT;

-- The same product can now be in the cart once per size.
-- The new rule is added first because MySQL needs an index that starts with user_id at all times.
ALTER TABLE cart_items ADD CONSTRAINT uq_cart_items_user_product_size UNIQUE (user_id, product_id, size);
ALTER TABLE cart_items DROP CONSTRAINT uq_cart_items_user_product;

-- Stays empty for orders placed before sizes existed.
ALTER TABLE order_items ADD COLUMN size VARCHAR(5);
