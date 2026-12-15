ALTER TABLE app_user
    ADD COLUMN phone_e164  varchar(16)
        CONSTRAINT ck_app_user_phone_e164 CHECK (phone_e164 ~ '^\+[1-9][0-9]{7,14}$'),
    ADD COLUMN avatar_code varchar(32),
    ADD COLUMN birth_date  date
        CONSTRAINT ck_app_user_birth_date CHECK (birth_date >= DATE '1900-01-01');
