-- The Google account whose contacts receive the customers, once it has given its consent: at most one row.
CREATE TABLE google_contacts_account (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    email VARCHAR(254) NOT NULL CHECK (email = lower(email)),
    -- Lets the back end reach the contacts without the account being signed in. Encrypted with the key of the
    -- configuration (ramonage.google-contacts.token-key), so that a copy of the database alone gives no access.
    refresh_token TEXT NOT NULL,
    -- The administrator who connected the account.
    connected_by VARCHAR(254) NOT NULL,
    connected_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
