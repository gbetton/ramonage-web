-- What the public pages say of the company, set by the administrators: a single row. Nothing shows until they fill it.
CREATE TABLE company_settings (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    -- In the usual form of French numbers, like customer.phone.
    phone VARCHAR(30),
    -- Who last changed them, an administrator's address; none for the row created here.
    updated_by VARCHAR(254),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO company_settings DEFAULT VALUES;
