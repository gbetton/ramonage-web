-- A phone number belongs to a single customer (#256), and is the same one in its two forms: "+33 6 12 34 56 78" is
-- "06 12 34 56 78". Every number is stored in one of them. This fails when customers already share a number: their
-- records have to be corrected first.
CREATE FUNCTION national_phone(text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
RETURN regexp_replace($1, '^\+33 ', '0');

CREATE UNIQUE INDEX customer_national_phone ON customer (national_phone(phone));
