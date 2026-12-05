CREATE INDEX message_deliveries_realtime_due_idx ON message_deliveries (subscriber_id, next_attempt_at, id)
    WHERE channel = 'REALTIME' AND status IN ('PENDING', 'PROCESSING', 'RETRYING');
