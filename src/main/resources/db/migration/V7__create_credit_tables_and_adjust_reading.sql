CREATE TABLE credit_wallet (
    user_id         uuid        PRIMARY KEY REFERENCES app_user (id),
    free_balance    bigint      NOT NULL DEFAULT 0 CONSTRAINT ck_credit_wallet_free_balance CHECK (free_balance >= 0),
    paid_balance    bigint      NOT NULL DEFAULT 0 CONSTRAINT ck_credit_wallet_paid_balance CHECK (paid_balance >= 0),
    cycle_no        integer     NOT NULL CONSTRAINT ck_credit_wallet_cycle_no CHECK (cycle_no >= 1),
    cycle_start     date        NOT NULL,
    granted_through date        NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE credit_ledger (
    id              bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id         uuid        NOT NULL REFERENCES app_user (id),
    entry_type      varchar(8)  NOT NULL
                    CONSTRAINT ck_credit_ledger_entry_type
                    CHECK (entry_type IN ('GRANT', 'DEBIT', 'REFUND', 'EXPIRE', 'TOPUP', 'ADJUST')),
    amount          bigint      NOT NULL,
    free_delta      bigint      NOT NULL,
    paid_delta      bigint      NOT NULL,
    balance_after   bigint      NOT NULL CONSTRAINT ck_credit_ledger_balance_after CHECK (balance_after >= 0),
    cycle_no        integer     NOT NULL CONSTRAINT ck_credit_ledger_cycle_no CHECK (cycle_no >= 1),
    reading_id      uuid        REFERENCES reading (id),
    followup_id     uuid,
    idempotency_key uuid,
    price_version   varchar(32),
    occurred_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_credit_ledger_amount CHECK (amount = free_delta + paid_delta),
    CONSTRAINT ck_credit_ledger_sign CHECK (
        (entry_type IN ('GRANT', 'REFUND', 'TOPUP') AND free_delta >= 0 AND paid_delta >= 0)
        OR (entry_type IN ('DEBIT', 'EXPIRE') AND free_delta <= 0 AND paid_delta <= 0)
        OR entry_type = 'ADJUST'),
    CONSTRAINT ck_credit_ledger_idempotency CHECK (
        entry_type NOT IN ('DEBIT', 'REFUND') OR idempotency_key IS NOT NULL)
);
CREATE INDEX ix_credit_ledger_user ON credit_ledger (user_id, id DESC);
CREATE INDEX ix_credit_ledger_reading ON credit_ledger (reading_id) WHERE reading_id IS NOT NULL;
CREATE UNIQUE INDEX ux_credit_ledger_debit_key ON credit_ledger (user_id, idempotency_key) WHERE entry_type = 'DEBIT';
CREATE UNIQUE INDEX ux_credit_ledger_refund_key ON credit_ledger (user_id, idempotency_key) WHERE entry_type = 'REFUND';
CREATE UNIQUE INDEX ux_credit_ledger_grant_cycle ON credit_ledger (user_id, cycle_no) WHERE entry_type = 'GRANT';
CREATE UNIQUE INDEX ux_credit_ledger_expire_cycle ON credit_ledger (user_id, cycle_no) WHERE entry_type = 'EXPIRE';

CREATE FUNCTION reject_credit_ledger_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'credit_ledger is append-only';
END;
$$;
CREATE TRIGGER trg_credit_ledger_append_only
    BEFORE UPDATE OR DELETE ON credit_ledger
    FOR EACH ROW EXECUTE FUNCTION reject_credit_ledger_mutation();

CREATE TABLE user_daily_activity (
    user_id       uuid NOT NULL REFERENCES app_user (id),
    activity_date date NOT NULL,
    PRIMARY KEY (user_id, activity_date)
);

DO $$
DECLARE
    constraint_name text;
BEGIN
    FOR constraint_name IN
        SELECT c.conname
        FROM pg_constraint c
        WHERE c.conrelid = 'reading'::regclass
          AND c.contype = 'c'
          AND (pg_get_constraintdef(c.oid) LIKE '%spread_type%'
               OR pg_get_constraintdef(c.oid) LIKE '%followup_count%')
    LOOP
        EXECUTE format('ALTER TABLE reading DROP CONSTRAINT %I', constraint_name);
    END LOOP;

    FOR constraint_name IN
        SELECT c.conname
        FROM pg_constraint c
        WHERE c.conrelid = 'reading_card'::regclass
          AND c.contype = 'c'
          AND pg_get_constraintdef(c.oid) LIKE '%position%'
    LOOP
        EXECUTE format('ALTER TABLE reading_card DROP CONSTRAINT %I', constraint_name);
    END LOOP;
END;
$$;

ALTER TABLE reading
    ADD CONSTRAINT ck_reading_spread_type
        CHECK (spread_type IN ('ONE_CARD', 'THREE_CARD', 'FIVE_CARD', 'SEVEN_CARD')),
    ADD CONSTRAINT ck_reading_daily_shape
        CHECK (kind <> 'DAILY' OR (spread_type = 'ONE_CARD' AND topic = 'GENERAL' AND time_frame IS NULL)),
    ADD CONSTRAINT ck_reading_spread_shape
        CHECK (kind <> 'SPREAD' OR (time_frame IS NOT NULL AND idempotency_key IS NOT NULL)),
    ADD CONSTRAINT ck_reading_followup_count CHECK (followup_count >= 0),
    ADD COLUMN credit_cost integer NOT NULL DEFAULT 0
        CONSTRAINT ck_reading_credit_cost CHECK (credit_cost >= 0),
    ADD COLUMN price_version varchar(32),
    ADD COLUMN question_limit smallint NOT NULL DEFAULT 1
        CONSTRAINT ck_reading_question_limit CHECK (question_limit >= 1),
    ADD COLUMN credit_refunded_at timestamptz;

ALTER TABLE reading_card
    ADD CONSTRAINT ck_reading_card_position_index CHECK (position_index BETWEEN 0 AND 6),
    ADD CONSTRAINT ck_reading_card_position
        CHECK (position IN ('DAILY', 'PAST', 'PRESENT', 'FUTURE', 'NEAR_FUTURE', 'ADVICE', 'OUTCOME',
                            'POSITION_1', 'POSITION_2', 'POSITION_3', 'POSITION_4', 'POSITION_5',
                            'POSITION_6', 'POSITION_7'));
