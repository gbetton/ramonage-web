-- Whether the account also let the app keep its backups in Google Drive. An account connected before was not asked for
-- it: its contacts, its calendar and its emails go on, and its next sign-in asks for everything.
ALTER TABLE google_contacts_account ADD COLUMN drive_granted BOOLEAN NOT NULL DEFAULT FALSE;
