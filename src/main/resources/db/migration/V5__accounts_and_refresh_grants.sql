CREATE TABLE accounts (
    id varchar(255) PRIMARY KEY,
    email varchar(255) NOT NULL UNIQUE,
    password_hash varchar(255) NOT NULL,
    role varchar(255) NOT NULL CHECK (role IN ('ADMIN', 'PUBLISHER', 'SUBSCRIBER'))
);

CREATE TABLE refresh_grants (
    digest varchar(255) PRIMARY KEY,
    account_id varchar(255) NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    expires_at bigint NOT NULL
);
CREATE INDEX refresh_grants_expiry_idx ON refresh_grants (expires_at);

ALTER TABLE topics ADD COLUMN owner_id varchar(255) REFERENCES accounts(id);
CREATE INDEX topics_owner_idx ON topics (owner_id);
