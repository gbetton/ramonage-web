-- The road from the appointment to the next one of its day, kept once measured so that the agenda never asks the
-- routing service again for it. With the places it was measured between: when the next appointment or an address
-- changes, the places no longer match, and the road is measured again rather than shown wrong.
ALTER TABLE appointment
    ADD COLUMN travel_from_latitude DOUBLE PRECISION,
    ADD COLUMN travel_from_longitude DOUBLE PRECISION,
    ADD COLUMN travel_to_latitude DOUBLE PRECISION,
    ADD COLUMN travel_to_longitude DOUBLE PRECISION,
    ADD COLUMN travel_meters DOUBLE PRECISION CHECK (travel_meters >= 0),
    ADD COLUMN travel_seconds DOUBLE PRECISION CHECK (travel_seconds >= 0),
    ADD CHECK (
        num_nulls(travel_from_latitude, travel_from_longitude, travel_to_latitude, travel_to_longitude,
                  travel_meters, travel_seconds) IN (0, 6)
    );
