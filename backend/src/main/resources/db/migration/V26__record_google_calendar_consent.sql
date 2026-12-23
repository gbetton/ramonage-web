-- Whether the account also let the app manage a calendar of its own. An account connected before was only asked for its
-- contacts: they stay connected, and its next sign-in asks for both.
ALTER TABLE google_contacts_account ADD COLUMN calendar_granted BOOLEAN NOT NULL DEFAULT FALSE;
