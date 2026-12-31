-- The longest road between a customer and the previous or the next appointment for a slot to be offered to them: a single
-- row, for the whole instance.
CREATE TABLE customer_nearness (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    -- Whether the maximum is in kilometers or in minutes of driving.
    travel VARCHAR(10) NOT NULL CHECK (travel IN ('distance', 'time')),
    maximum INTEGER NOT NULL CHECK (maximum BETWEEN 10 AND 60 AND maximum % 10 = 0),
    -- Who last changed it, an administrator's address; none for the maximum given here.
    updated_by VARCHAR(254),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The maximum until an administrator changes it.
INSERT INTO customer_nearness (travel, maximum) VALUES ('distance', 10);
