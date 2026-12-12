-- The absences of the instance: a whole day when it has no times, else a time slot of that day, in France. The
-- appointment form shows them, but they stay bookable.
CREATE TABLE absence (
    id UUID PRIMARY KEY,
    day DATE NOT NULL,
    start_time TIME,
    end_time TIME,
    text VARCHAR(200),
    -- Who created and last changed the absence: the administrators' addresses.
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((start_time IS NULL AND end_time IS NULL) OR start_time < end_time)
);

-- The appointment form reads the absences of a month, and the administrators page the ones to come.
CREATE INDEX absence_day ON absence (day);
