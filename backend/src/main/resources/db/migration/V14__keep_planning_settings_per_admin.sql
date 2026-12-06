-- How each administrator plans the appointments, for their own account: a row once they change the defaults. The
-- primary administrator is not in the admin table, hence no foreign key: the row of an administrator removed stays,
-- and is theirs again if they are added back.
CREATE TABLE admin_planning_settings (
    -- Google addresses are case-insensitive: they are stored in lower case, as in the admin table.
    email VARCHAR(254) PRIMARY KEY CHECK (email = lower(email)),
    -- How the road to the other appointments of the day is shown: as a distance or a driving time.
    travel VARCHAR(10) NOT NULL CHECK (travel IN ('distance', 'time')),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The settings shared by all the administrators until now: each one now starts from the defaults.
DROP TABLE planning_settings;
