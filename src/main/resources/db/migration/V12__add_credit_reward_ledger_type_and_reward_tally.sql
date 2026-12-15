ALTER TABLE credit_ledger
    ADD COLUMN source_ref varchar(64);

ALTER TABLE credit_ledger
    DROP CONSTRAINT ck_credit_ledger_entry_type,
    DROP CONSTRAINT ck_credit_ledger_sign,
    DROP CONSTRAINT ck_credit_ledger_idempotency;

ALTER TABLE credit_ledger
    ADD CONSTRAINT ck_credit_ledger_entry_type
        CHECK (entry_type IN ('GRANT', 'DEBIT', 'REFUND', 'EXPIRE', 'TOPUP', 'ADJUST', 'REWARD')),
    ADD CONSTRAINT ck_credit_ledger_sign CHECK (
        (entry_type IN ('GRANT', 'REFUND', 'TOPUP', 'REWARD') AND free_delta >= 0 AND paid_delta >= 0)
        OR (entry_type IN ('DEBIT', 'EXPIRE') AND free_delta <= 0 AND paid_delta <= 0)
        OR entry_type = 'ADJUST'),
    ADD CONSTRAINT ck_credit_ledger_idempotency CHECK (
        entry_type NOT IN ('DEBIT', 'REFUND', 'REWARD') OR idempotency_key IS NOT NULL),
    ADD CONSTRAINT ck_credit_ledger_reward_shape CHECK (
        entry_type <> 'REWARD' OR (amount > 0 AND source_ref IS NOT NULL AND btrim(source_ref) <> ''));

CREATE UNIQUE INDEX ux_credit_ledger_reward_source ON credit_ledger (user_id, source_ref) WHERE entry_type = 'REWARD';
CREATE UNIQUE INDEX ux_credit_ledger_reward_key ON credit_ledger (user_id, idempotency_key) WHERE entry_type = 'REWARD';

CREATE TABLE reward_tally (
    user_id       uuid   NOT NULL REFERENCES app_user (id),
    tally_date    date   NOT NULL,
    earned_tokens bigint NOT NULL CONSTRAINT ck_reward_tally_earned_tokens CHECK (earned_tokens >= 0),
    PRIMARY KEY (user_id, tally_date)
);
