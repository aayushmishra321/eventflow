# Design decisions

- Map-backed repositories are the local demo default. PostgreSQL persists topics, messages, subscribers, subscriptions and delivery records.
- A partial unique index permits one active subscription per subscriber and topic while retaining inactive membership records. A delivery belongs to a specific subscription, so replacement subscriptions do not inherit old backlog.
- PostgreSQL commits the message and its realtime delivery records together before dispatch. A pending record can be replayed when the subscriber reconnects. An acknowledgment uses a conditional update and preserves the initial timestamp.
- The bounded priority queue moves WebSocket transport off the publish request thread. See the [concurrency model](concurrency.md) for admission, policy and ordering.
- Email and realtime use separate retry policies and worker capacity. Persistent delivery records carry leases, attempt counts, retry times and dead-letter state. See [durable delivery](delivery.md).
