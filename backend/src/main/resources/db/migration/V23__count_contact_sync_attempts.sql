-- How many times sending this failed while Google was unavailable: given up after a few, so that one Google never takes
-- does not hold back the others.
ALTER TABLE contact_sync_queue ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0;
