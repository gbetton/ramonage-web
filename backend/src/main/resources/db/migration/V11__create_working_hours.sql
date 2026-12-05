-- The working hours of the instance, a morning and an afternoon: a single row. Appointments are scheduled within them.
CREATE TABLE working_hours (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    morning_start TIME NOT NULL,
    morning_end TIME NOT NULL,
    afternoon_start TIME NOT NULL,
    afternoon_end TIME NOT NULL,
    -- Who last changed them, an administrator's address; none for the hours given here.
    updated_by VARCHAR(254),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (morning_start < morning_end AND morning_end <= afternoon_start AND afternoon_start < afternoon_end)
);

-- The hours until an administrator changes them.
INSERT INTO working_hours (morning_start, morning_end, afternoon_start, afternoon_end)
VALUES ('08:00', '12:00', '13:00', '18:00');
