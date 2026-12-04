-- The customers of the chimney-sweeping service and their contact details.
CREATE TABLE customer (
    id UUID PRIMARY KEY,
    first_name VARCHAR(100),
    last_name VARCHAR(100) NOT NULL CHECK (last_name <> ''),
    -- In its usual form, such as 06 12 34 56 78 or +33 6 12 34 56 78.
    phone VARCHAR(30) NOT NULL,
    -- In lower case.
    email VARCHAR(254) CHECK (email = lower(email)),
    address VARCHAR(300) NOT NULL CHECK (address <> ''),
    notes VARCHAR(2000),
    -- Who created and last changed the customer: the administrators' addresses.
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The list is sorted by name, ignoring the case.
CREATE INDEX customer_name ON customer (lower(last_name), lower(first_name));
