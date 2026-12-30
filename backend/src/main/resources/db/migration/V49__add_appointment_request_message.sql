-- What the customer adds to a request for the visit, if anything: as long as the notes of an appointment at most.
ALTER TABLE appointment_request ADD COLUMN message VARCHAR(2000);
