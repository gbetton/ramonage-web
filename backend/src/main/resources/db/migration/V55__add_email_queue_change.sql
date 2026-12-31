-- The change of the history that an email tells, whose dates it gives: the appointment may be deleted by the time the
-- email is sent. Null for an email that tells no change. No foreign key, like calendar_sync_queue: an email whose change
-- is forgotten has nothing to say any more.
ALTER TABLE email_queue ADD COLUMN change_id BIGINT;
