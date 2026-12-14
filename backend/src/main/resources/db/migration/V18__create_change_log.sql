-- Each creation, change and deletion of a customer or an appointment: the history shown in the app. Kept 90 days,
-- like the synchronization with Google Contacts, since it holds the name of a customer who may have been deleted.
CREATE TABLE change_log (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subject VARCHAR(11) NOT NULL CHECK (subject IN ('customer', 'appointment')),
    -- The customer or the appointment, which may have been deleted since: no foreign key.
    record_id UUID NOT NULL,
    -- The name of the customer at the time of the change.
    customer_name VARCHAR(201) NOT NULL,
    action VARCHAR(10) NOT NULL CHECK (action IN ('create', 'update', 'delete')),
    -- The fields that an update changed, by their name in the API.
    changed_fields TEXT[] NOT NULL DEFAULT '{}',
    -- When an appointment takes place: after an update, or before a deletion.
    starts_at TIMESTAMPTZ,
    duration_minutes INTEGER,
    -- When an updated appointment took place before.
    previous_starts_at TIMESTAMPTZ,
    previous_duration_minutes INTEGER,
    -- The administrator who made the change.
    done_by VARCHAR(254) NOT NULL,
    done_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The history is read from the latest.
CREATE INDEX change_log_latest ON change_log (done_at DESC, id DESC);

-- The customer change that a synchronization sent, shown with it; null for the customers sent when the account was
-- connected, and for the operations kept before. No foreign key: the synchronization may be written before the change
-- is committed, and both are forgotten after the same time.
ALTER TABLE contact_sync ADD COLUMN change_id BIGINT;
CREATE INDEX contact_sync_change ON contact_sync (change_id);
