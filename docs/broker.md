# Routing, retention, and delivery history

Broadcast is the default. A subscriber with no consumer group receives each matching publication for that topic. Set `filterContains` on a subscription to match a case-sensitive substring in the content. Set `consumerGroup` to opt into a named group within that topic. Each group receives a publication through one eligible member, chosen by a stable hash of the message ID and group name. The chosen member keeps the delivery across retries and reconnects. This version does not reassign the delivery if the chosen member goes offline.

A topic can specify `retentionSeconds`. A publication can specify `ttlSeconds`. The earlier deadline applies when both are present. Expired messages become ineligible for delivery and acknowledgement immediately, and a scheduled cleanup removes their messages, delivery history and publish idempotency keys in batches. A transport already in progress may finish after expiry.

Use `correlationId` to trace a publication across HTTP and delivery channels. EventFlow defaults it to the message ID. In the secure profile, administrators can inspect subscribers with `GET /api/subscribers`, publishers with `GET /api/publishers`, and delivery history with `GET /api/deliveries/history?messageId=<id>`. These endpoints take `offset` and `limit`.

## Webhooks

The operator configures one allowlisted public HTTPS endpoint via `EVENTFLOW_WEBHOOK_URL` and a Base64-encoded 32-byte-or-longer secret via `EVENTFLOW_WEBHOOK_SECRET`. Set `webhook: true` on a subscription to add webhook transport alongside WebSocket and email. Clients cannot provide destination URLs. The HTTP client rejects nonpublic addresses at connection resolution, uses standard TLS verification, disables redirects and sets connect, response and socket deadlines.

Verify `X-EventFlow-Signature` using HMAC-SHA256 over the ASCII Unix timestamp, a period, and the exact JSON request bytes. Use a constant-time comparison and reject stale timestamps. The `X-EventFlow-Delivery` header carries the stable delivery ID for deduplication. The webhook worker retries temporary transport errors and HTTP 408, 429 and 5xx responses independently of email and WebSocket delivery.
