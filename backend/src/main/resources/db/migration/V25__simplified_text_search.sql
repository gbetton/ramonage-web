-- The search of the customers compares texts in lower case, without accents nor spaces: "Élise  Martin" and
-- "elise martin" look the same, as they did when the front end searched the list.
CREATE EXTENSION IF NOT EXISTS unaccent;

CREATE FUNCTION simplified(text) RETURNS text
LANGUAGE sql STABLE PARALLEL SAFE
RETURN regexp_replace(lower(unaccent($1)), '\s+', '', 'g');
