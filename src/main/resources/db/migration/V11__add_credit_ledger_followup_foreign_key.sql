ALTER TABLE credit_ledger
    ADD CONSTRAINT fk_credit_ledger_followup FOREIGN KEY (followup_id) REFERENCES followup (id);
CREATE INDEX ix_credit_ledger_followup ON credit_ledger (followup_id) WHERE followup_id IS NOT NULL;
