CREATE TABLE llm_provider_config (
    code                 varchar(16) PRIMARY KEY
                         CONSTRAINT ck_llm_provider_config_code CHECK (code IN ('openai', 'claude', 'deepseek')),
    enabled              boolean     NOT NULL DEFAULT false,
    model                varchar(64) NOT NULL
                         CONSTRAINT ck_llm_provider_config_model CHECK (btrim(model) <> ''),
    timeout_ms           integer     NOT NULL
                         CONSTRAINT ck_llm_provider_config_timeout CHECK (timeout_ms > 0),
    max_output_tokens    integer     NOT NULL
                         CONSTRAINT ck_llm_provider_config_max_output CHECK (max_output_tokens > 0),
    priority             smallint    NOT NULL
                         CONSTRAINT ck_llm_provider_config_priority CHECK (priority >= 1),
    api_key_env          varchar(64) NOT NULL
                         CONSTRAINT ck_llm_provider_config_api_key_env CHECK (api_key_env ~ '^LLM_[A-Z0-9_]+_API_KEY$'),
    revision             integer     NOT NULL DEFAULT 1
                         CONSTRAINT ck_llm_provider_config_revision CHECK (revision >= 1),
    last_idempotency_key uuid,
    updated_by           uuid,
    updated_at           timestamptz NOT NULL DEFAULT now()
);

COMMENT ON COLUMN llm_provider_config.api_key_env IS 'Name of the environment variable holding the API key. The key itself is never stored.';

INSERT INTO llm_provider_config (code, enabled, model, timeout_ms, max_output_tokens, priority, api_key_env)
VALUES ('openai', false, 'gpt-6-luna', 25000, 4096, 1, 'LLM_OPENAI_API_KEY'),
       ('claude', false, 'claude-haiku-5-5', 25000, 4096, 2, 'LLM_CLAUDE_API_KEY'),
       ('deepseek', false, 'deepseek-flash', 25000, 4096, 3, 'LLM_DEEPSEEK_API_KEY');
