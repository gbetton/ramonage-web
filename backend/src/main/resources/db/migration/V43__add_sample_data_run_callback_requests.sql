-- The sample callback requests asked for, to handle and already handled, and how many were added; none in the generations
-- asked for before.
ALTER TABLE sample_data_run
    ADD COLUMN callback_requests_to_handle INTEGER NOT NULL DEFAULT 0
        CHECK (callback_requests_to_handle BETWEEN 0 AND 50),
    ADD COLUMN callback_requests_handled INTEGER NOT NULL DEFAULT 0
        CHECK (callback_requests_handled BETWEEN 0 AND 50),
    ADD COLUMN callback_requests_added INTEGER NOT NULL DEFAULT 0;
