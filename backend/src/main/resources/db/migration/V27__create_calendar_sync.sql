-- The calendar that the app created in the connected Google account, for the appointments: at most one row.
CREATE TABLE google_calendar (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    -- The account it belongs to: another account needs a calendar of its own.
    account VARCHAR(254) NOT NULL,
    calendar_id VARCHAR(255) NOT NULL
);

-- The appointments that have an event in that calendar, or may have one when Google did not answer. The event has the
-- id of its appointment. No foreign key: kept after the appointment is deleted, until its event is deleted too.
CREATE TABLE google_calendar_event (
    appointment_id UUID PRIMARY KEY
);

-- The appointments whose event is to bring up to date, in order: written in the same transaction as the appointment,
-- so that a change is never lost, and deleted once sent. Each is sent as it is by then, or deleted if it is gone.
CREATE TABLE calendar_sync_queue (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id UUID NOT NULL,
    -- The change of the history that is sent; null when there is none, such as once the account is connected.
    change_id BIGINT,
    -- The administrator who made the change, or asked to send the appointment.
    done_by VARCHAR(254) NOT NULL,
    -- How many times sending it failed while Google was unavailable: given up after a few.
    attempts INTEGER NOT NULL DEFAULT 0
);

-- What became of each appointment change sent to Google Calendar, shown with it in the history; and the failures of
-- those sent without a change.
CREATE TABLE calendar_sync (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id UUID NOT NULL,
    -- No foreign key: both are forgotten after the same time.
    change_id BIGINT UNIQUE,
    -- Why the appointment did not reach Google Calendar; null once it did.
    failure VARCHAR(30) CHECK (failure IN ('not-connected', 'access-revoked', 'google-unavailable', 'google-refused')),
    -- Without a change, the appointment as it was, since no line of the history tells it.
    customer_name VARCHAR(201),
    starts_at TIMESTAMPTZ,
    duration_minutes INTEGER,
    done_by VARCHAR(254) NOT NULL,
    done_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (change_id IS NOT NULL OR num_nulls(customer_name, starts_at, duration_minutes) = 0)
);
CREATE INDEX calendar_sync_appointment ON calendar_sync (appointment_id);
