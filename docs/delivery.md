# Durable delivery and retries

Clients can supply an `Idempotency-Key` on publish. Keys are scoped to a topic. Reusing a key with the same content and normalized priority returns the original message ID and schedules no extra work. Reusing it with a different payload returns HTTP 409. PostgreSQL enforces uniqueness and keeps keys after restart.

Publishing commits the message and separate realtime, email, and opted-in webhook delivery records in one transaction. These records double as a durable dispatch queue in the PostgreSQL profile. In-memory scheduling handles the fast path. The recovery workers poll for due or abandoned work and attempt to queue it again.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> PROCESSING : Claim
    PROCESSING --> DELIVERED : Transport accepts
    PROCESSING --> RETRYING : Temporary failure
    PROCESSING --> DEAD_LETTER : Permanent failure or exhausted budget
    PROCESSING --> PROCESSING : Lease expires and another attempt claims
    RETRYING --> PROCESSING : Retry is due
    DELIVERED --> ACKNOWLEDGED : Realtime client acknowledges
    DEAD_LETTER --> PENDING : Operator retry
```

A claim increments the attempt count, sets a lease deadline and assigns a random token. A stale worker cannot complete an attempt after another worker claims it. Workers release database locks before invoking transport. Temporary failures use bounded exponential backoff with jitter. Invalid or unauthenticated mail configuration and inactive realtime memberships can go straight to dead letter. SMTP acceptance does not promise delivery to the recipient's inbox.

Email, webhook, and realtime have independent retry budgets and workers. Realtime pending work only starts when a subscriber has a live connection. Already delivered but unacknowledged messages can replay on a new connection. Clients must deduplicate using the message ID. A crash after a transport accepts a message and before the result is persisted can cause a repeated send.

On localhost, use `GET /api/deliveries/dead-letter?offset=0&limit=100` to inspect failed deliveries and `POST /api/deliveries/dead-letter/{deliveryId}/retry` to reset a delivery's retry budget. A retry still requires an eligible subscription and a connected subscriber for realtime delivery. Configure delay, maximum attempts, lease and poll interval using `eventflow.email.*`, `eventflow.realtime.*`, and `eventflow.webhook.*`.
