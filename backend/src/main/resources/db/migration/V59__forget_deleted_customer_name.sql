-- The name of a deleted customer leaves the history with them, and nothing but their identifier waits for Google.
-- Empty rather than null, which the version of the back end deployed until now cannot read.
UPDATE change_log c SET customer_name = ''
WHERE c.customer_id IS NULL OR NOT EXISTS (SELECT 1 FROM customer WHERE id = c.customer_id);

UPDATE contact_sync s SET customer_name = ''
WHERE NOT EXISTS (SELECT 1 FROM customer WHERE id = s.customer_id);

-- Those sent for a change have no name of their own.
UPDATE calendar_sync g SET customer_name = ''
WHERE g.customer_name IS NOT NULL
    AND (g.customer_id IS NULL OR NOT EXISTS (SELECT 1 FROM customer WHERE id = g.customer_id));

-- The deletion of a customer waits as their identifier alone, with the change of the history that is sent, if any, and
-- whoever deleted them.
ALTER TABLE contact_sync_queue ADD COLUMN customer_id UUID;
ALTER TABLE contact_sync_queue ADD COLUMN change_id BIGINT;
ALTER TABLE contact_sync_queue DROP CONSTRAINT contact_sync_queue_kind_check;
ALTER TABLE contact_sync_queue DROP CONSTRAINT contact_sync_queue_check;
ALTER TABLE contact_sync_queue DROP CONSTRAINT contact_sync_queue_check1;

UPDATE contact_sync_queue
SET kind = 'deletion', customer_id = CAST(change -> 'customer' ->> 'id' AS UUID), done_by = change ->> 'by',
    change_id = CAST(change ->> 'changeId' AS BIGINT), change = NULL
WHERE kind = 'change' AND change ->> 'change' = 'DELETED';

-- The other changes of a deleted customer have nothing to send any more. Compared as texts: a change that cannot be
-- read is dropped too.
DELETE FROM contact_sync_queue
WHERE kind = 'change'
    AND NOT EXISTS (SELECT 1 FROM customer WHERE CAST(id AS TEXT) = change -> 'customer' ->> 'id');

ALTER TABLE contact_sync_queue
    ADD CONSTRAINT contact_sync_queue_kind CHECK (kind IN ('change', 'catch-up', 'delete-orphans', 'deletion')),
    ADD CONSTRAINT contact_sync_queue_change CHECK ((kind = 'change') = (change IS NOT NULL)),
    ADD CONSTRAINT contact_sync_queue_done_by CHECK ((kind IN ('catch-up', 'deletion')) = (done_by IS NOT NULL)),
    ADD CONSTRAINT contact_sync_queue_deletion CHECK ((kind = 'deletion') = (customer_id IS NOT NULL)),
    ADD CONSTRAINT contact_sync_queue_change_id CHECK (kind = 'deletion' OR change_id IS NULL);
