-- Neither read nor written since V41: a customer signs in with the address of their record. Its unique constraint and
-- its check go with it.
ALTER TABLE customer_account DROP COLUMN email;
