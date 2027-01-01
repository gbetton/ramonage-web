-- The customer that each line of the history is about, by identifier: two customers may have the same name. No foreign
-- key, as the lines outlive the customer. Null when it is not known: see below.
ALTER TABLE change_log ADD COLUMN customer_id UUID;
ALTER TABLE calendar_sync ADD COLUMN customer_id UUID;

UPDATE change_log SET customer_id = record_id WHERE subject = 'customer';

-- From the appointment, as it is now: a line written before it was given to another customer is about the previous one,
-- who is not known, and so are the lines of an appointment already deleted.
UPDATE change_log c SET customer_id = a.customer_id
FROM appointment a
WHERE c.subject = 'appointment' AND a.id = c.record_id
    AND NOT EXISTS (
        SELECT 1 FROM change_log later
        WHERE later.subject = 'appointment' AND later.record_id = c.record_id AND later.id > c.id
            AND 'customer' = ANY (later.changed_fields)
    );

UPDATE calendar_sync g SET customer_id = c.customer_id FROM change_log c WHERE c.id = g.change_id;

-- Those without a change, the same way.
UPDATE calendar_sync g SET customer_id = a.customer_id
FROM appointment a
WHERE g.change_id IS NULL AND a.id = g.appointment_id
    AND NOT EXISTS (
        SELECT 1 FROM change_log later
        WHERE later.subject = 'appointment' AND later.record_id = g.appointment_id AND later.done_at > g.done_at
            AND 'customer' = ANY (later.changed_fields)
    );
