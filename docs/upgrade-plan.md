# EventFlow upgrade plan

The first upgraded release targets a single process. Preserve the broadcast workflow, REST payloads, plain console simulation, default local home page and WebSocket replay. Keep the endpoint paths stable where security permits. The PostgreSQL profile is the durability target. The in-memory profile remains a fast local demo and test fixture.

## Audit findings

| Area | Current behavior and risk |
| --- | --- |
| API | Controllers validate inputs and call service interfaces. Subscription responses currently expose the domain object. Topic listing is unbounded. |
| Storage | Five repositories hold mutable domain objects in maps. Topic subjects and socket references are process-local. Every restart loses message and delivery state. |
| Concurrency | Services synchronize on the same repository while sending WebSocket messages. One slow connection can delay unrelated topics, acknowledgments and subscription changes. |
| Delivery | Publish stores a message and immediately iterates the current subscribers. Realtime uses pending, delivered and acknowledged states. Replay identifies recipients by subscriber and topic, so a replacement subscription can inherit a previous subscription's unacknowledged messages. |
| Email and priority | SMTP jobs use a bounded executor, but failed and rejected jobs are only logged. Priority is metadata, and no work scheduler uses it. |
| Security | Subscriber IDs determine presence and acknowledgement authority. There is no login or topic ownership. The default bind and Compose port mapping limit use to localhost. |
| Operations | Actuator health exists. Storage health, queue metrics, delivery metrics, dashboards, load tests and CI remain upgrade targets. |

## Phase gates

| Phase | Implementation | Validation gate |
| --- | --- | --- |
| 1. Stabilize | Consolidate runtime configuration, tie replay to the original subscription and serialize explicit DTOs. Capture existing workflow behavior with integration tests. | REST and WebSocket tests cover validation, old and replacement subscriptions, replay and acknowledgment. |
| 2. Persist | Keep domain repository ports. Implement dedicated JPA persistence mappings with profile-specific adapters. Store identities and history in tables, and retain socket state in memory. Migrate schema with Flyway, enforce relational constraints and paginate sorted queries. Wire PostgreSQL in Compose. | Migrations run on PostgreSQL. Exercise duplicate subscriptions, rollback, pagination and persistence after restart. Compare behavior against the in-memory profile. |
| 3. Schedule | Serialize conflicting mutations at the smallest useful scope. Keep network I/O outside locks and transactions. Add bounded queue admission and a selectable priority scheduler with stable FIFO ties and aging. Use dedicated workers with graceful shutdown. | Concurrent tests cover unrelated topics, subscription changes, saturation, FIFO ties and eventual selection of low-priority work. |
| 4. Deliver reliably | Commit the message, per-recipient delivery records and dispatch work together. Claim due work from durable storage with recoverable leases. Add publish idempotency, conditional acknowledgments, attempt counts, jittered retries and dead-letter management. | Test duplicate publish requests, crashes between send and status persistence, leases, retry recovery, failure classification and manual dead-letter replay. |
| 5. Authorize | Add BCrypt credentials, JWT access tokens, hashed rotating refresh tokens and role/ownership checks. Bind WebSocket presence and acknowledgments to the authenticated identity. Rate-limit by principal or client before login, and restrict origins. | Assert authorization at resource boundaries, invalid/expired JWT handling, refresh reuse and revocation, and authenticated socket handshakes. |
| 6. Extend | Route delivery through channel adapters for WebSocket, SMTP and signed, destination-validated webhooks. Add correlation IDs, retention, TTL, filters, publisher management, delivery history and opt-in consumer groups. | Verify broadcast remains the default. Test group assignment, expiration, filtering, webhook destination policy, signatures and retry independence. |
| 7. Observe | Instrument low-cardinality Micrometer metrics, worker and database health, and correlated logs. Provide Prometheus and Grafana configuration and a React/TypeScript dashboard integrated with authorized REST and socket APIs. | Assert health and telemetry behavior and exercise the dashboard against a running engine. |
| 8. Exercise | Run JVM, browser and PostgreSQL suites in CI. Add JaCoCo and dependency scanning. Validate the Compose stack and stress the system with progressive load. | Publish measured coverage and benchmark results, including the runtime, test setup, limits, latency percentiles and resource usage. |
| 9. Explain | Update README and Mermaid architecture, UML, ER, publish, retry and authentication diagrams. Add OpenAPI and API exploration. | Follow setup instructions from a clean checkout and review claims against actual test and load results. |

## Design boundaries

- Publish success means persistence committed in the PostgreSQL profile. Later worker failures are reported on the corresponding delivery.
- Realtime delivery is at least once while eligible and retained. Clients deduplicate by message ID. Stable queue ordering governs claims for equal-priority items. Parallel transport, retries and reconnects can reorder arrival.
- Subscription uniqueness applies to active membership. A later subscription has a distinct ID so delivery history and acknowledgments remain attributable.
- Keep API/admin access closed by default as authentication is developed. Keep destination validation close to webhook transport and check the connection target, including redirects and DNS resolution.
- Measure coverage and load on the resulting implementation. Record any missing service or resource limits in the report.
