-- The generations of sample customers and appointments asked for on the test instance, in the background: the
-- page shows the latest ones and what became of them.
CREATE TABLE sample_data_run (
    id UUID PRIMARY KEY,
    requested_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    requested_by VARCHAR(254) NOT NULL,
    customer_count INTEGER NOT NULL CHECK (customer_count BETWEEN 0 AND 200),
    max_kilometers INTEGER NOT NULL CHECK (max_kilometers BETWEEN 1 AND 100),
    with_appointments BOOLEAN NOT NULL,
    days INTEGER NOT NULL CHECK (days BETWEEN 1 AND 180),
    state VARCHAR(10) NOT NULL DEFAULT 'pending' CHECK (state IN ('pending', 'running', 'done', 'failed')),
    customers_added INTEGER NOT NULL DEFAULT 0,
    appointments_added INTEGER NOT NULL DEFAULT 0,
    -- Why it stopped, when it failed.
    failure VARCHAR(20)
        CHECK (failure IN ('no-departure', 'addresses-not-found', 'address-service', 'interrupted')),
    finished_at TIMESTAMPTZ,
    CHECK ((state = 'failed') = (failure IS NOT NULL)),
    CHECK ((state IN ('done', 'failed')) = (finished_at IS NOT NULL))
);

CREATE INDEX sample_data_run_requested_at ON sample_data_run (requested_at DESC);
