-- A customer who signs in with Google has an account without a password, until they choose one.
ALTER TABLE customer_account ALTER COLUMN password_hash DROP NOT NULL;
