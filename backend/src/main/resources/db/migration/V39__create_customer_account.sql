-- The accounts of the customers: none until the customer has chosen a password. It goes with the customer.
CREATE TABLE customer_account (
    customer_id UUID PRIMARY KEY REFERENCES customer (id) ON DELETE CASCADE,
    -- What the customer signs in with: the address of their record when they opened the account. A record that gets
    -- another address loses its account.
    email VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    -- As written by Spring Security, with the name of its algorithm first.
    password_hash VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The links sent by email to choose a password. Each works once, until it expires.
CREATE TABLE customer_link (
    -- The SHA-256 of the token in the link, which is kept nowhere.
    token_hash BYTEA PRIMARY KEY CHECK (length(token_hash) = 32),
    customer_id UUID NOT NULL REFERENCES customer (id) ON DELETE CASCADE,
    -- The address it was sent to, which it proves to be the customer's.
    email VARCHAR(254) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

-- Finds the links to delete with a customer.
CREATE INDEX customer_link_customer ON customer_link (customer_id);

-- The addresses that asked for a link, until the background work looks for their customer, a few seconds later. An
-- address that is no customer's waits here like the others, so that nothing tells them apart from outside.
CREATE TABLE customer_link_request (
    email VARCHAR(254) PRIMARY KEY,
    requested_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
