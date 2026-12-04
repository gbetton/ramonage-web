-- The Google contact of each customer sent to Google Contacts, to change or delete that contact later. No foreign
-- key: the link of a deleted customer is kept until its contact is deleted too.
CREATE TABLE google_contact_link (
    customer_id UUID PRIMARY KEY,
    -- people/c... in the People API.
    resource_name VARCHAR(255) NOT NULL
);

-- What became of each customer change sent to Google Contacts: the history shown in the app.
CREATE TABLE contact_sync (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id UUID NOT NULL,
    -- The name at the time of the change: the customer may have been deleted since.
    customer_name VARCHAR(201) NOT NULL,
    action VARCHAR(10) NOT NULL CHECK (action IN ('create', 'update', 'delete')),
    -- Why the change did not reach Google Contacts; null when it did.
    failure VARCHAR(30) CHECK (failure IN ('not-connected', 'access-revoked', 'google-unavailable', 'google-refused')),
    -- The administrator who made the change.
    done_by VARCHAR(254) NOT NULL,
    done_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The history is read from the latest.
CREATE INDEX contact_sync_latest ON contact_sync (done_at DESC, id DESC);
