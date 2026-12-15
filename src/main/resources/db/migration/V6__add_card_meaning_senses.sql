ALTER TABLE card_meaning ADD COLUMN senses jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(senses) = 'array');
