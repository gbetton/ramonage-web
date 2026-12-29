-- How long each kind of service usually takes, in minutes: a single row. An appointment for both lasts their sum.
CREATE TABLE service_duration (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    chimney_sweeping_minutes INTEGER NOT NULL,
    roof_cleaning_minutes INTEGER NOT NULL,
    -- Who last changed them, an administrator's address; none for the durations given here.
    updated_by VARCHAR(254),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Slots of 30 minutes, like the appointments.
    CHECK (chimney_sweeping_minutes BETWEEN 30 AND 480 AND chimney_sweeping_minutes % 30 = 0),
    CHECK (roof_cleaning_minutes BETWEEN 30 AND 480 AND roof_cleaning_minutes % 30 = 0)
);

-- The durations until an administrator changes them.
INSERT INTO service_duration (chimney_sweeping_minutes, roof_cleaning_minutes) VALUES (60, 120);
