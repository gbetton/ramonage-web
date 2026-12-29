-- Whether the link was asked for to replace a forgotten password; else, to choose the first one.
ALTER TABLE customer_link_request
    ADD COLUMN forgotten BOOLEAN NOT NULL DEFAULT false;
