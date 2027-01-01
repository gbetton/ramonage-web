-- What the administrators are alerted of: a client that went on far beyond a limit. Kept for a day, so that an attack
-- that goes on gives a single alert, then deleted, as an IP address is personal data.
CREATE TABLE attempt_alert (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- Which kind of attempt, never what was typed.
    attempt VARCHAR(50) NOT NULL CHECK (attempt <> ''),
    -- An IPv4 address, or the network of an IPv6 one.
    client VARCHAR(60) NOT NULL CHECK (client <> ''),
    -- The customer signed in, if any.
    customer_id UUID REFERENCES customer (id) ON DELETE CASCADE,
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Finds the alerts to delete with a customer.
CREATE INDEX attempt_alert_customer ON attempt_alert (customer_id);

-- The emails to send about it, deleted once sent: one for each administrator, so that only those that failed are sent
-- again.
CREATE TABLE attempt_alert_email (
    alert_id BIGINT NOT NULL REFERENCES attempt_alert (id) ON DELETE CASCADE,
    -- Without a foreign key: the primary administrator is not in the admin table.
    admin_email VARCHAR(254) NOT NULL CHECK (admin_email = lower(admin_email)),
    -- How many times sending it failed: given up after a few.
    attempts INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (alert_id, admin_email)
);
