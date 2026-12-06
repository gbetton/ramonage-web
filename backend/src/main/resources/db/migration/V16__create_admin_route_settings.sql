-- Where the day routes of each administrator start and end: a row once they enter a departure address. As for
-- admin_planning_settings, no foreign key: the primary administrator is not in the admin table.
CREATE TABLE admin_route_settings (
    -- Google addresses are case-insensitive: they are stored in lower case, as in the admin table.
    email VARCHAR(254) PRIMARY KEY CHECK (email = lower(email)),
    departure_address VARCHAR(500) NOT NULL,
    -- Where the address is, located when it is saved; null when the geocoding service did not find it.
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((latitude IS NULL) = (longitude IS NULL))
);
