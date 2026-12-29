-- The appointments that the customers ask for, until an administrator answers. A request takes nothing in the agenda.
-- It goes with its customer.
CREATE TABLE appointment_request (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customer (id) ON DELETE CASCADE,
    services TEXT[] NOT NULL CHECK (
        services <@ ARRAY['chimney-sweeping', 'roof-cleaning'] AND cardinality(services) > 0
    ),
    state VARCHAR(9) NOT NULL DEFAULT 'waiting' CHECK (state IN ('waiting', 'accepted', 'refused', 'cancelled')),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- One waiting request at most for a customer.
CREATE UNIQUE INDEX appointment_request_waiting ON appointment_request (customer_id) WHERE state = 'waiting';
-- The customer space reads the latest request of a customer, and deleting a customer finds its requests.
CREATE INDEX appointment_request_customer ON appointment_request (customer_id, sent_at DESC);

-- When the customer would like to be visited: one to three starts, in order of preference.
CREATE TABLE appointment_request_slot (
    request_id UUID NOT NULL REFERENCES appointment_request (id) ON DELETE CASCADE,
    position SMALLINT NOT NULL CHECK (position BETWEEN 1 AND 3),
    starts_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (request_id, position)
);
