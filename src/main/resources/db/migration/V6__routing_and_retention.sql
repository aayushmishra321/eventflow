ALTER TABLE topics ADD COLUMN retention_seconds bigint CHECK (retention_seconds BETWEEN 1 AND 31536000);
ALTER TABLE subscriptions
    ADD COLUMN consumer_group varchar(255),
    ADD COLUMN filter_contains varchar(255);
ALTER TABLE messages
    ADD COLUMN ttl_seconds bigint CHECK (ttl_seconds BETWEEN 1 AND 31536000),
    ADD COLUMN expires_at bigint,
    ADD COLUMN correlation_id varchar(255);
CREATE INDEX messages_expiry_idx ON messages (expires_at, id) WHERE expires_at IS NOT NULL;
CREATE INDEX message_deliveries_history_idx ON message_deliveries (created_at DESC, id);
