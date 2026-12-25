-- What the visitor needs, at least one service. The requests sent before it was asked, and those of the version of the
-- back end already deployed, are for chimney sweeping.
ALTER TABLE callback_request
    ADD COLUMN services TEXT[] NOT NULL DEFAULT '{chimney-sweeping}' CHECK (
        services <@ ARRAY['chimney-sweeping', 'roof-cleaning'] AND cardinality(services) > 0
    );
