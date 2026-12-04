-- A Google contact belongs to one customer at most: deleting a customer must never delete the contact of another,
-- such as someone of the same household with the same phone. A contact linked twice before stays with one of its
-- customers; the other gets its own contact at its next change.
DELETE FROM google_contact_link AS duplicate
USING google_contact_link AS kept
WHERE duplicate.resource_name = kept.resource_name AND duplicate.customer_id > kept.customer_id;

ALTER TABLE google_contact_link ADD CONSTRAINT google_contact_link_resource_name UNIQUE (resource_name);
