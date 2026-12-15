CREATE TABLE reading (
    id                  uuid        PRIMARY KEY,
    user_id             uuid        NOT NULL REFERENCES app_user (id),
    kind                varchar(8)  NOT NULL CHECK (kind IN ('DAILY', 'SPREAD')),
    spread_type         varchar(12) NOT NULL CHECK (spread_type IN ('ONE_CARD', 'THREE_CARD', 'FIVE_CARD')),
    topic               varchar(24) NOT NULL
                        CHECK (topic IN ('LOVE', 'CAREER', 'FINANCE', 'FAMILY_RELATIONSHIPS', 'SELF', 'GENERAL')),
    time_frame          varchar(16) CHECK (time_frame IN ('ONE_WEEK', 'ONE_MONTH', 'THREE_MONTHS', 'SIX_MONTHS')),
    draw_date           date,
    status              varchar(16) NOT NULL DEFAULT 'CREATED'
                        CHECK (status IN ('CREATED', 'DRAWN', 'INTERPRETING', 'COMPLETED', 'FAILED', 'STOPPED_CRISIS')),
    interpret_attempts  smallint    NOT NULL DEFAULT 0 CHECK (interpret_attempts BETWEEN 0 AND 2),
    result_source       varchar(12) CHECK (result_source IN ('LLM', 'KB_FALLBACK', 'MIXED')),
    followup_count      smallint    NOT NULL DEFAULT 0 CHECK (followup_count BETWEEN 0 AND 3),
    reversal_mode       varchar(16) NOT NULL CHECK (reversal_mode IN ('OFF', 'BLOCKED', 'OPPOSITE')),
    deck_id             varchar(32) NOT NULL REFERENCES deck (id),
    content_version_id  integer     NOT NULL REFERENCES content_version (id),
    model               varchar(64),
    prompt_version      varchar(32),
    idempotency_key     uuid,
    quota_week_start    date,
    quota_refunded_at   timestamptz,
    question_expires_at timestamptz NOT NULL,
    content_purged_at   timestamptz,
    lease_owner         varchar(64),
    lease_until         timestamptz,
    created_at          timestamptz NOT NULL DEFAULT now(),
    drawn_at            timestamptz,
    completed_at        timestamptz,
    updated_at          timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, idempotency_key),
    CHECK ((kind = 'DAILY') = (draw_date IS NOT NULL)),
    CHECK (kind <> 'DAILY'  OR (spread_type = 'ONE_CARD' AND topic = 'GENERAL' AND time_frame IS NULL)),
    CHECK (kind <> 'SPREAD' OR (spread_type IN ('THREE_CARD', 'FIVE_CARD') AND time_frame IS NOT NULL
                                AND idempotency_key IS NOT NULL AND quota_week_start IS NOT NULL))
);
CREATE UNIQUE INDEX ux_reading_daily   ON reading (user_id, draw_date) WHERE kind = 'DAILY';
CREATE INDEX ix_reading_history        ON reading (user_id, created_at DESC, id DESC);
CREATE INDEX ix_reading_purge          ON reading (question_expires_at) WHERE content_purged_at IS NULL;
CREATE INDEX ix_reading_stuck          ON reading (updated_at) WHERE status IN ('INTERPRETING', 'FAILED');

CREATE TABLE reading_card (
    reading_id     uuid        NOT NULL REFERENCES reading (id),
    position_index smallint    NOT NULL CHECK (position_index BETWEEN 0 AND 4),
    position       varchar(16) NOT NULL
                   CHECK (position IN ('DAILY', 'PAST', 'PRESENT', 'FUTURE', 'NEAR_FUTURE', 'ADVICE', 'OUTCOME')),
    card_id        smallint    NOT NULL REFERENCES card (id),
    is_reversed    boolean     NOT NULL,
    deck_id        varchar(32) NOT NULL REFERENCES deck (id),
    picked_index   smallint    CHECK (picked_index BETWEEN 0 AND 77),
    drawn_at       timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (reading_id, position_index),
    UNIQUE (reading_id, position),
    UNIQUE (reading_id, card_id),
    UNIQUE (reading_id, picked_index)
);

CREATE TABLE reading_content (
    reading_id    uuid         PRIMARY KEY REFERENCES reading (id),
    question_text varchar(500),
    card_texts    jsonb,
    overview      text,
    advice        jsonb,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE llm_call (
    id             bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reading_id     uuid        NOT NULL REFERENCES reading (id),
    followup_id    uuid,
    attempt        smallint    NOT NULL CHECK (attempt BETWEEN 1 AND 2),
    model          varchar(64) NOT NULL,
    prompt_version varchar(32) NOT NULL,
    input_tokens   integer     NOT NULL DEFAULT 0 CHECK (input_tokens >= 0),
    output_tokens  integer     NOT NULL DEFAULT 0 CHECK (output_tokens >= 0),
    cost_micro_usd bigint      NOT NULL DEFAULT 0 CHECK (cost_micro_usd >= 0),
    latency_ms     integer,
    outcome        varchar(16) NOT NULL
                   CHECK (outcome IN ('OK', 'SCHEMA_INVALID', 'CARD_MISMATCH', 'TIMEOUT',
                                      'PROVIDER_ERROR', 'CRISIS', 'OUTPUT_BLOCKED')),
    created_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_llm_call_reading ON llm_call (reading_id);
CREATE INDEX ix_llm_call_time    ON llm_call (created_at);

CREATE TABLE audit_log (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    actor_type  varchar(8)  NOT NULL CHECK (actor_type IN ('USER', 'SYSTEM', 'STAFF')),
    actor_id    varchar(64),
    action      varchar(40) NOT NULL,
    entity_type varchar(24) NOT NULL,
    entity_id   varchar(64) NOT NULL,
    request_id  varchar(64),
    details     jsonb       NOT NULL DEFAULT '{}'
);
CREATE INDEX ix_audit_entity ON audit_log (entity_type, entity_id, occurred_at);
CREATE INDEX ix_audit_time   ON audit_log (occurred_at);

CREATE FUNCTION reject_audit_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_log is append-only';
END;
$$;
CREATE TRIGGER trg_audit_append_only
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION reject_audit_mutation();
