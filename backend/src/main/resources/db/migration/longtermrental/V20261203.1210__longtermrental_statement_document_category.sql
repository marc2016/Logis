-- Utility statement PDFs created before categories existed get „Nebenkostenabrechnung“ (change tenancy-unit-documents).
UPDATE core.documents d SET category = 'UTILITY_STATEMENT'
WHERE d.owner_type = 'longtermrental.tenancy'
  AND d.category IS NULL
  AND EXISTS (SELECT 1 FROM longtermrental.utility_statement_results r WHERE r.document_id = d.id);
