-- The fictitious customers added to fill a local test instance (see SampleDataSeeder): they are never sent to Google
-- Contacts, and are added again only if some of them are missing. Without a foreign key: a sample customer deleted is
-- still known as one when its deletion reaches the contact sync, in the background.
CREATE TABLE sample_customer (
    customer_id UUID PRIMARY KEY
);
