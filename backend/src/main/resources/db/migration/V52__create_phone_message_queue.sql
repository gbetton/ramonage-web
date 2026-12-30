-- The messages to send to the administrators' phones, written in the same transaction as the request they tell of and
-- deleted once sent: one for each phone, so that only the ones that failed are sent again.
CREATE TABLE phone_message_queue (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Which kind of request it tells of, and nothing else about it.
    kind VARCHAR(50) NOT NULL CHECK (kind <> ''),
    -- A phone removed meanwhile gets no message any more.
    installation_id VARCHAR(100) NOT NULL REFERENCES admin_phone (installation_id) ON DELETE CASCADE,
    -- How many times sending it failed: given up after a few.
    attempts INTEGER NOT NULL DEFAULT 0,
    queued_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Finds the messages to delete with a phone.
CREATE INDEX phone_message_queue_phone ON phone_message_queue (installation_id);
