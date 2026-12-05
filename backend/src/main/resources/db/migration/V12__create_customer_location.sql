-- Where the address of each customer is, found by the IGN Géoplateforme geocoding service, to measure the road from
-- one customer to another. Located in the background after each change, and again when the address changes.
CREATE TABLE customer_location (
    customer_id UUID PRIMARY KEY REFERENCES customer (id) ON DELETE CASCADE,
    -- The address located: when the customer's address is no longer the same, the location is out of date.
    address VARCHAR(300) NOT NULL,
    -- In degrees (WGS 84); both null when the service found no address close enough.
    latitude DOUBLE PRECISION CHECK (latitude BETWEEN -90 AND 90),
    longitude DOUBLE PRECISION CHECK (longitude BETWEEN -180 AND 180),
    located_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((latitude IS NULL) = (longitude IS NULL))
);
