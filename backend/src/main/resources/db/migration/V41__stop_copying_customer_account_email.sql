-- A customer signs in with the address of their record, read through customer_id: the account no longer copies it.
-- The column stays for now, as the previous version of the back end still writes it; a later migration drops it.
ALTER TABLE customer_account ALTER COLUMN email DROP NOT NULL;
