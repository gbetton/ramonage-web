-- The heating appliances of each customer. The customers added before have no insert type nor heating system until
-- they are changed: the app then asks for at least one of each. Their flue pipe is "no", the default.
ALTER TABLE customer
    ADD COLUMN inserts TEXT[] NOT NULL DEFAULT '{}' CHECK (inserts <@ ARRAY['wood', 'gas', 'oil']),
    -- Whether a connecting flue pipe is present.
    ADD COLUMN flue_pipe BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN heating_systems TEXT[] NOT NULL DEFAULT '{}' CHECK (
        heating_systems <@ ARRAY[
            'wood-stove', 'insert', 'open-fireplace', 'oil-stove', 'oil-boiler', 'range-cooker', 'cesa'
        ]
    );
