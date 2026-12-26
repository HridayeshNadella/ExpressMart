-- Demo money, not real money. Accounts that already exist get the same 1000 as new ones.
ALTER TABLE users ADD COLUMN balance DECIMAL(12, 2) NOT NULL DEFAULT 1000.00;
ALTER TABLE users ALTER COLUMN balance DROP DEFAULT;

-- What the customer paid, and so gets back after cancelling. Orders from before demo money cost nothing.
ALTER TABLE orders ADD COLUMN paid DECIMAL(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE orders ALTER COLUMN paid DROP DEFAULT;
