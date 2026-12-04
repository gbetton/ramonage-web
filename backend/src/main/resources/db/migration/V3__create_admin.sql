-- The administrators added in the app. The primary administrator comes from the instance's configuration and is
-- not stored here.
CREATE TABLE admin (
    -- Google addresses are case-insensitive: they are stored in lower case.
    email VARCHAR(254) PRIMARY KEY CHECK (email = lower(email)),
    display_name VARCHAR(120),
    -- The administrator who added this one.
    added_by VARCHAR(254) NOT NULL,
    added_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
