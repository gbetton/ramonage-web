-- The instance (test or production) this database belongs to: a single row, written on the first start.
CREATE TABLE instance (
    singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
    id VARCHAR(20) NOT NULL CHECK (id IN ('test', 'production'))
);
