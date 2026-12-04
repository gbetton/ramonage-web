-- The index of V4 does not follow the order of the list (first names missing first, then the id), so PostgreSQL
-- sorted the whole table on each read. This one matches it exactly.
DROP INDEX customer_name;
CREATE INDEX customer_list_order ON customer (lower(last_name), lower(first_name) NULLS FIRST, id);
