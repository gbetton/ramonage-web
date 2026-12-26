-- The customer created from the request, with whom it is deleted; NULL without one, as for every request already sent.
ALTER TABLE callback_request
    ADD COLUMN customer_id UUID REFERENCES customer (id) ON DELETE CASCADE;

-- Finds the requests to delete with a customer.
CREATE INDEX callback_request_customer ON callback_request (customer_id);
