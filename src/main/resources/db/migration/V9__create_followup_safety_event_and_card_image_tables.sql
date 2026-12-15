CREATE TABLE card_image (
    deck_id     varchar(32)  NOT NULL REFERENCES deck (id),
    card_id     smallint     NOT NULL REFERENCES card (id),
    storage_key varchar(255) NOT NULL,
    alt_text_vi varchar(255) NOT NULL,
    sha256      bytea        NOT NULL CHECK (octet_length(sha256) = 32),
    PRIMARY KEY (deck_id, card_id)
);

CREATE TABLE followup (
    id                 uuid        PRIMARY KEY,
    reading_id         uuid        NOT NULL REFERENCES reading (id),
    user_id            uuid        NOT NULL REFERENCES app_user (id),
    idempotency_key    uuid        NOT NULL,
    status             varchar(10) NOT NULL DEFAULT 'PENDING'
                       CHECK (status IN ('PENDING', 'ANSWERED', 'FAILED')),
    fail_reason        varchar(16) CHECK (fail_reason IN ('LLM_ERROR', 'TIMEOUT', 'OUTPUT_BLOCKED', 'CRISIS', 'STALE')),
    reversal_mode      varchar(16) NOT NULL CHECK (reversal_mode IN ('OFF', 'BLOCKED', 'OPPOSITE')),
    deck_id            varchar(32) NOT NULL REFERENCES deck (id),
    content_version_id integer     NOT NULL REFERENCES content_version (id),
    model              varchar(64),
    prompt_version     varchar(32),
    credit_cost        integer     NOT NULL DEFAULT 0 CHECK (credit_cost >= 0),
    credit_refunded_at timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    answered_at        timestamptz,
    failed_at          timestamptz,
    UNIQUE (reading_id, idempotency_key),
    CHECK ((status = 'FAILED') = (fail_reason IS NOT NULL)),
    CHECK (credit_refunded_at IS NULL OR status = 'FAILED')
);
CREATE INDEX ix_followup_reading ON followup (reading_id, created_at);
CREATE INDEX ix_followup_stuck   ON followup (created_at) WHERE status = 'PENDING';

CREATE TABLE followup_content (
    followup_id   uuid         PRIMARY KEY REFERENCES followup (id),
    question_text varchar(500) NOT NULL,
    answer_text   text,
    created_at    timestamptz  NOT NULL DEFAULT now()
);

ALTER TABLE llm_call
    ADD CONSTRAINT fk_llm_call_followup FOREIGN KEY (followup_id) REFERENCES followup (id);

CREATE TABLE safety_event (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     uuid        REFERENCES app_user (id),
    layer       varchar(16) NOT NULL
                CHECK (layer IN ('PRE_CLASSIFIER', 'LLM_FLAG', 'OUTPUT_FILTER', 'RATE_LIMIT')),
    category    varchar(24) NOT NULL
                CHECK (category IN ('CRISIS', 'PROMPT_INJECTION', 'MEDICAL', 'LEGAL', 'INVESTMENT',
                                    'EXTRA_CARD_UPSELL', 'CARD_MISMATCH', 'OTHER')),
    reading_id  uuid        REFERENCES reading (id),
    followup_id uuid        REFERENCES followup (id),
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_safety_event_time ON safety_event (created_at, layer, category);

CREATE TABLE product_event (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     uuid        REFERENCES app_user (id),
    reading_id  uuid        REFERENCES reading (id),
    event_type  varchar(40) NOT NULL,
    props       jsonb       NOT NULL DEFAULT '{}',
    occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_product_event_type_time ON product_event (event_type, occurred_at);
