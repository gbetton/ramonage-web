-- Sends once the customers that never reached Google Contacts, such as those created in a burst before the sync was
-- paced and the changes Google could not take were dropped (issue #116); on behalf of whoever connected the account.
INSERT INTO contact_sync_queue (kind, done_by)
SELECT 'catch-up', connected_by FROM google_contacts_account
WHERE NOT EXISTS (SELECT 1 FROM contact_sync_queue WHERE kind = 'catch-up');
