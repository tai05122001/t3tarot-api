CREATE TABLE mission_definition (
    code                 varchar(16) PRIMARY KEY
                         CONSTRAINT ck_mission_definition_code CHECK (code ~ '^[a-z][a-z0-9_]*$'),
    mission_group        varchar(8)  NOT NULL
                         CONSTRAINT ck_mission_definition_group CHECK (mission_group IN ('DAILY', 'EXPLORE')),
    enabled              boolean     NOT NULL DEFAULT false,
    revision             integer     NOT NULL DEFAULT 1
                         CONSTRAINT ck_mission_definition_revision CHECK (revision >= 1),
    last_idempotency_key uuid,
    updated_by           uuid,
    updated_at           timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE mission_definition_version (
    mission_code  varchar(16) NOT NULL REFERENCES mission_definition (code),
    version       integer     NOT NULL
                  CONSTRAINT ck_mission_definition_version_version CHECK (version >= 1),
    enabled       boolean     NOT NULL,
    mission_group varchar(8)  NOT NULL
                  CONSTRAINT ck_mission_definition_version_group CHECK (mission_group IN ('DAILY', 'EXPLORE')),
    sort_order    smallint    NOT NULL,
    reward_tokens bigint      NOT NULL
                  CONSTRAINT ck_mission_definition_version_reward CHECK (reward_tokens > 0),
    goal          integer
                  CONSTRAINT ck_mission_definition_version_goal CHECK (goal IS NULL OR goal >= 1),
    effective_from date       NOT NULL,
    created_by    uuid,
    created_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (mission_code, version)
);
CREATE INDEX ix_mission_definition_version_effective ON mission_definition_version (mission_code, effective_from DESC);

CREATE TABLE mission_settings (
    id                   smallint    PRIMARY KEY CONSTRAINT ck_mission_settings_singleton CHECK (id = 1),
    daily_cap_tokens     bigint      NOT NULL
                         CONSTRAINT ck_mission_settings_daily_cap CHECK (daily_cap_tokens >= 1),
    streak_goal_days     integer     NOT NULL
                         CONSTRAINT ck_mission_settings_streak_goal CHECK (streak_goal_days >= 1),
    streak_bonus_tokens  bigint      NOT NULL
                         CONSTRAINT ck_mission_settings_streak_bonus CHECK (streak_bonus_tokens >= 0),
    revision             integer     NOT NULL DEFAULT 1
                         CONSTRAINT ck_mission_settings_revision CHECK (revision >= 1),
    last_idempotency_key uuid,
    updated_by           uuid,
    updated_at           timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE mission_settings_version (
    version             integer     PRIMARY KEY
                        CONSTRAINT ck_mission_settings_version_version CHECK (version >= 1),
    daily_cap_tokens    bigint      NOT NULL
                        CONSTRAINT ck_mission_settings_version_daily_cap CHECK (daily_cap_tokens >= 1),
    streak_goal_days    integer     NOT NULL
                        CONSTRAINT ck_mission_settings_version_streak_goal CHECK (streak_goal_days >= 1),
    streak_bonus_tokens bigint      NOT NULL
                        CONSTRAINT ck_mission_settings_version_streak_bonus CHECK (streak_bonus_tokens >= 0),
    effective_from      date        NOT NULL,
    created_by          uuid,
    created_at          timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_mission_settings_version_effective ON mission_settings_version (effective_from DESC);

CREATE FUNCTION reject_mission_version_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END;
$$;
CREATE TRIGGER trg_mission_definition_version_append_only
    BEFORE UPDATE OR DELETE ON mission_definition_version
    FOR EACH ROW EXECUTE FUNCTION reject_mission_version_mutation();
CREATE TRIGGER trg_mission_settings_version_append_only
    BEFORE UPDATE OR DELETE ON mission_settings_version
    FOR EACH ROW EXECUTE FUNCTION reject_mission_version_mutation();

INSERT INTO mission_definition (code, mission_group, enabled)
VALUES ('flip', 'DAILY', true),
       ('read', 'DAILY', false),
       ('share', 'DAILY', false),
       ('ask', 'EXPLORE', true),
       ('lib', 'EXPLORE', false),
       ('rev', 'EXPLORE', false);

INSERT INTO mission_definition_version (mission_code, version, enabled, mission_group, sort_order, reward_tokens, goal, effective_from)
VALUES ('flip', 1, true, 'DAILY', 1, 2, NULL, DATE '2026-01-01'),
       ('read', 1, false, 'DAILY', 2, 1, NULL, DATE '2026-01-01'),
       ('share', 1, false, 'DAILY', 3, 2, NULL, DATE '2026-01-01'),
       ('ask', 1, true, 'EXPLORE', 4, 3, NULL, DATE '2026-01-01'),
       ('lib', 1, false, 'EXPLORE', 5, 5, 10, DATE '2026-01-01'),
       ('rev', 1, false, 'EXPLORE', 6, 2, NULL, DATE '2026-01-01');

INSERT INTO mission_settings (id, daily_cap_tokens, streak_goal_days, streak_bonus_tokens)
VALUES (1, 5, 7, 15);

INSERT INTO mission_settings_version (version, daily_cap_tokens, streak_goal_days, streak_bonus_tokens, effective_from)
VALUES (1, 5, 7, 15, DATE '2026-01-01');
