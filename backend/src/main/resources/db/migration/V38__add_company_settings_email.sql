-- The address the customers write to, shown in their space and in its emails; none until an administrator sets it.
ALTER TABLE company_settings ADD COLUMN email VARCHAR(254);
