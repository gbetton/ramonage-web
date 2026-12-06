-- How the appointments are planned, set by the administrators: a single row.
CREATE TABLE planning_settings (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    -- How the road to the other appointments of the day is shown: as a distance or a driving time.
    travel VARCHAR(10) NOT NULL CHECK (travel IN ('distance', 'time')),
    -- Who last changed them, an administrator's address; none for the settings given here.
    updated_by VARCHAR(254),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO planning_settings (travel) VALUES ('distance');
