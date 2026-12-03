-- Categories of documents (change tenancy-unit-documents). Existing documents keep NULL („Sonstiges“).
ALTER TABLE core.documents ADD COLUMN category VARCHAR(32);
