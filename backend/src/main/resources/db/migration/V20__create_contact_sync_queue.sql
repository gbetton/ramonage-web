-- What waits to reach Google Contacts, in order: written in the same transaction as the customer, so that a change
-- is never lost, and deleted once sent. Sent in the background, through Cloud Tasks on Cloud Run.
CREATE TABLE contact_sync_queue (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- A customer change; the customers without a contact, once the account is connected; or the contacts of the
    -- customers deleted while Google could not be reached.
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('change', 'catch-up', 'delete-orphans')),
    -- The change, as published, in JSON: the customer as stored, or as it was before its deletion.
    change JSONB CHECK ((kind = 'change') = (change IS NOT NULL)),
    -- For a catch-up: the administrator who connected the account.
    done_by VARCHAR(254) CHECK ((kind = 'catch-up') = (done_by IS NOT NULL))
);
