-- The appointments of the customers: chimney-sweeping visits. An appointment is deleted with its customer.
CREATE TABLE appointment (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customer (id) ON DELETE CASCADE,
    starts_at TIMESTAMPTZ NOT NULL,
    -- One day at most.
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes BETWEEN 1 AND 1440),
    notes VARCHAR(2000),
    -- Who created and last changed the appointment: the administrators' addresses.
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The agenda reads the appointments of a week.
CREATE INDEX appointment_starts_at ON appointment (starts_at);
-- Deleting a customer finds its appointments.
CREATE INDEX appointment_customer ON appointment (customer_id);
