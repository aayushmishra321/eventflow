ALTER TABLE subscriptions ADD COLUMN webhook boolean NOT NULL DEFAULT false;
ALTER TABLE message_deliveries DROP CONSTRAINT message_deliveries_channel_check;
ALTER TABLE message_deliveries ADD CONSTRAINT message_deliveries_channel_check
    CHECK (channel IN ('EMAIL', 'REALTIME', 'WEBHOOK'));
CREATE INDEX message_deliveries_webhook_due_idx ON message_deliveries (next_attempt_at, id)
    WHERE channel = 'WEBHOOK' AND status IN ('PENDING', 'PROCESSING', 'RETRYING');
