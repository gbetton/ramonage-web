-- Whether the account also let the app send emails. An account connected before was not asked for it: its contacts and
-- its calendar stay connected, and its next sign-in asks for everything.
ALTER TABLE google_contacts_account ADD COLUMN email_granted BOOLEAN NOT NULL DEFAULT FALSE;
