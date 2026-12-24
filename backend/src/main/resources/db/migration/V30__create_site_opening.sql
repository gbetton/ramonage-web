-- What the primary administrator opened to the visitors of this instance: a single row. All is closed until then.
CREATE TABLE site_opening (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    public_site BOOLEAN NOT NULL DEFAULT FALSE,
    -- Who last changed it, an administrator's address; none for the row created here.
    updated_by VARCHAR(254),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO site_opening DEFAULT VALUES;
