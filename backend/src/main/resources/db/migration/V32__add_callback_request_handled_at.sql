-- When an administrator marked the request as handled; NULL while it is to handle, as every request already sent.
ALTER TABLE callback_request
    ADD COLUMN handled_at TIMESTAMPTZ;
