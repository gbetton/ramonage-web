-- The emails to send, written in the same transaction as what causes them and deleted once sent. Neither the address
-- nor the text is kept here: the feature that asked for the email writes it when it is sent.
CREATE TABLE email_queue (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- What the email is for: chosen by the feature that writes it.
    kind VARCHAR(50) NOT NULL CHECK (kind <> ''),
    -- Whom it is for: a deleted customer gets no email any more.
    customer_id UUID NOT NULL REFERENCES customer (id) ON DELETE CASCADE,
    -- How many times sending it failed: given up after a few.
    attempts INTEGER NOT NULL DEFAULT 0,
    queued_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Finds the emails to delete with a customer.
CREATE INDEX email_queue_customer ON email_queue (customer_id);
