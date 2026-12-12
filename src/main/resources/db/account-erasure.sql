-- Apply with the team's PostgreSQL schema before enabling SD20.
CREATE TABLE IF NOT EXISTS account_erasures (
    account_id uuid PRIMARY KEY REFERENCES ims_users (user_id),
    storage_keys jsonb NOT NULL CHECK (jsonb_typeof(storage_keys) = 'array'),
    recipient_ids jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(recipient_ids) = 'array')
);

ALTER TABLE account_erasures ADD COLUMN IF NOT EXISTS recipient_ids jsonb NOT NULL DEFAULT '[]'::jsonb
    CHECK (jsonb_typeof(recipient_ids) = 'array');
