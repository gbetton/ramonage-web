-- Who answered a request, by their address, and when; and the appointment made by accepting it, until it is deleted.
ALTER TABLE appointment_request
    ADD COLUMN answered_by VARCHAR(254),
    ADD COLUMN answered_at TIMESTAMPTZ,
    ADD COLUMN appointment_id UUID REFERENCES appointment (id) ON DELETE SET NULL;

-- Deleting an appointment finds its request.
CREATE UNIQUE INDEX appointment_request_appointment ON appointment_request (appointment_id);
