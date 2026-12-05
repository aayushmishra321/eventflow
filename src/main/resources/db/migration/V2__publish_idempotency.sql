ALTER TABLE messages ADD COLUMN idempotency_key varchar(128);
CREATE UNIQUE INDEX messages_topic_idempotency_idx ON messages (topic_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
