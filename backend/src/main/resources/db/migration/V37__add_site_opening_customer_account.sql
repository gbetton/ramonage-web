-- Whether the customers can open their account, once the public site is open too: closed, it closes this one as well,
-- whose own setting is kept.
ALTER TABLE site_opening ADD COLUMN customer_account BOOLEAN NOT NULL DEFAULT FALSE;
