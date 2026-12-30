-- The phones of the administrators, registered by the Android app to be told of the new requests, until they sign out,
-- lose their access, or Firebase no longer knows the phone.
CREATE TABLE admin_phone (
    -- The Firebase installation ID of the app on the phone: a phone is registered once, for the last one signed in on it.
    installation_id VARCHAR(100) PRIMARY KEY CHECK (installation_id <> ''),
    -- Without a foreign key: the primary administrator is not in the admin table.
    admin_email VARCHAR(254) NOT NULL CHECK (admin_email = lower(admin_email)),
    registered_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
