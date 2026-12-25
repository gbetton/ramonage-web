-- The insert types of a visitor who needs chimney sweeping; none when they gave no answer, as for the requests sent
-- before it was asked.
ALTER TABLE callback_request
    ADD COLUMN inserts TEXT[] NOT NULL DEFAULT '{}' CHECK (inserts <@ ARRAY['wood', 'gas', 'oil']),
    ADD CONSTRAINT callback_request_inserts_for_sweeping CHECK (
        inserts = '{}' OR 'chimney-sweeping' = ANY(services)
    );
