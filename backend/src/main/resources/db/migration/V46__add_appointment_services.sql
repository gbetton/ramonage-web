-- What the appointment is for, at least one service. Those already recorded, and those of the version of the back end
-- already deployed, are for chimney sweeping.
ALTER TABLE appointment
    ADD COLUMN services TEXT[] NOT NULL DEFAULT '{chimney-sweeping}' CHECK (
        services <@ ARRAY['chimney-sweeping', 'roof-cleaning'] AND cardinality(services) > 0
    );
