ALTER TABLE message_deliveries DROP CONSTRAINT message_deliveries_status_check;
ALTER TABLE message_deliveries
    ADD CONSTRAINT message_deliveries_status_check
        CHECK (status IN ('PENDING', 'PROCESSING', 'DELIVERED', 'ACKNOWLEDGED', 'RETRYING', 'DEAD_LETTER')),
    ADD COLUMN attempt_count integer NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    ADD COLUMN next_attempt_at bigint NOT NULL DEFAULT 0,
    ADD COLUMN lease_token varchar(255),
    ADD COLUMN failure_reason varchar(255);

CREATE INDEX message_deliveries_email_due_idx ON message_deliveries (next_attempt_at, id)
    WHERE channel = 'EMAIL' AND status IN ('PENDING', 'PROCESSING', 'RETRYING');
CREATE INDEX message_deliveries_dead_letter_idx ON message_deliveries (created_at, id)
    WHERE status = 'DEAD_LETTER';
