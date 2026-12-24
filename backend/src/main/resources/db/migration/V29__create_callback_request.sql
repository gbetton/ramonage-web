-- What a visitor who is not a customer yet gave on the home page, to be called back. No link to a customer.
CREATE TABLE callback_request (
    id UUID PRIMARY KEY,
    last_name VARCHAR(100) NOT NULL CHECK (last_name <> ''),
    first_name VARCHAR(100) NOT NULL CHECK (first_name <> ''),
    -- In the usual form of French numbers, like customer.phone.
    phone VARCHAR(30) NOT NULL,
    town VARCHAR(100) NOT NULL CHECK (town <> ''),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
