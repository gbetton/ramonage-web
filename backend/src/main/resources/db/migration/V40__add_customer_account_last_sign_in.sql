-- When the customer last signed in, with whatever means; empty until the first time. A customer who signs in is not
-- inactive, even without an appointment.
ALTER TABLE customer_account ADD COLUMN last_sign_in_at TIMESTAMPTZ;
