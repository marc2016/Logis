-- When and to whom the PDF of a result was mailed (change utility-statement-mail). Existing results: not sent.
ALTER TABLE longtermrental.utility_statement_results
    ADD COLUMN sent_at TIMESTAMPTZ,
    ADD COLUMN sent_to VARCHAR(2000);
