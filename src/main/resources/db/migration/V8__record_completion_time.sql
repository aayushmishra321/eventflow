ALTER TABLE message_deliveries ADD COLUMN completed_at bigint;
CREATE INDEX message_deliveries_completion_idx ON message_deliveries (completed_at DESC) WHERE completed_at IS NOT NULL;
