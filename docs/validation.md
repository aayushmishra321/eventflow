# Implementation and validation

| Phase | Main files | Concepts and verified behavior |
| --- | --- | --- |
| 1. Audit and stabilization | `docs/upgrade-plan.md`, `application.yml`, `MessageDelivery`, `MessageService`, `SubscriptionResponse` | A delivery is tied to its original subscription. Tests cover replay, unsubscribe, resubscribe and acknowledgements. Spring configuration uses one primary file. |
| 2. Persistence | `repository/postgres/`, `PublicationStore`, `application-postgres.yml`, `V1__eventflow_schema.sql` | JPA adapters preserve repository ports. Flyway migrations, partial unique indexes and atomic publication preserve consistency. PostgreSQL tests cover rollback, duplicate active subscriptions and process restart. |
| 3. Concurrency and scheduling | `messaging/DispatchQueue`, `SchedulingPolicy`, `TopicLocks`, `SubscriberService` | Lock striping protects membership changes. Bounded producer/consumer work, priority aging and separate transport handling prevent slow connections from blocking unrelated topics. Tests cover saturation, FIFO ties, draining and contention. |
| 4. Durable processing | `MessageDelivery`, `EmailDeliveryWorker`, `RealtimeRecovery`, `RetryPolicy`, `DeadLetterController`, migrations V2–V4 | Leases fence stale workers. Compare-and-set transitions prevent duplicate acknowledgements. Tests cover equivalent concurrent publishes, idempotency after restart, email expiry and retry, and recovery on a live socket. |
| 5. Authentication | `security/`, REST controllers, `WebSocketConfig`, migration V5 | BCrypt and signed JWTs establish identity. One-time refresh and socket tickets prevent reuse. Ownership checks constrain publish, subscription and acknowledgement requests. Tests cover invalid and expired tokens, foreign-resource access and PostgreSQL grant rotation. |
| 6. Broker capabilities | `RecipientSelector`, `MessageRetention`, `WebhookTransport`, `OutboundDeliveryWorker`, history and directory controllers, migrations V6–V7 | Broadcast and group selection are separate modes. TTL removes expired work. Webhook DNS validation is applied to the addresses used for the TLS connection, with disabled redirects and HMAC signatures. Unit tests verify filtering, group routing, retention, destination validation and signing. |
| 7. Monitoring and console | `BrokerOverview`, `SystemController`, `frontend/`, `ops/`, migration V8 | Micrometer gauges sample retained state and active work. The console combines REST snapshots with a push-based subscriber stream. The PostgreSQL and security tests check broker metrics and scrape authorization. |
| 8. Delivery engineering | `Dockerfile`, `docker-compose.yml`, `.github/workflows/ci.yml`, `benchmarks/`, JaCoCo in `pom.xml` | The multi-stage build uses Java 21 for the backend and packages the React build. CI defines PostgreSQL integration, test artifact upload, frontend checks, container build and dependency vulnerability scanning. |
| 9. Documentation | `README.md`, `docs/`, `OpenApiConfig` | OpenAPI generation and Swagger UI are verified by HTTP tests. The docs describe configuration, flow, ordering, rollout and trade-offs. |

## Reproduction

Run `mvn verify` with Docker Desktop running for the PostgreSQL suite. Read the JaCoCo HTML report under `target/site/jacoco/index.html`. The default local environment uses `mvn spring-boot:run`. From `frontend`, use `npm ci`, `npm run lint`, `npm test`, and `npm run build`. The GitHub Actions workflow is defined in the repository and runs after the changes are pushed or opened as a pull request.

Use `python benchmarks/run-local.py 100 500 1000` after packaging to run the local six-second cohorts. Pass `--java <path>` to select the runtime and set `EVENTFLOW_LOAD_SECONDS` or `EVENTFLOW_LOAD_RATE` to adjust the workload. The generator connects ten subscribers to each topic, mixes LOW and HIGH priority work, samples the application process CPU ratio, JVM heap and queue depth, and reconnects five subscribers after each stage. The JSON Lines output is in `target/benchmark-results.jsonl`.

## Verified checks and coverage

- The final Maven `verify` run passed 24 tests, with 0 failures and 0 skips. It ran PostgreSQL 18 through Testcontainers, verified all eight migrations and tested Swagger UI and OpenAPI generation.
- The frontend passed ESLint, two Vitest tests, TypeScript checking and the Vite production build.
- The final Java 21 Compose smoke test verified PostgreSQL-backed application health, rejection of anonymous REST requests, the packaged React console, Grafana dashboard provisioning and an authenticated Prometheus scrape. It used temporary services and volumes.
- JaCoCo measured 77.7% line coverage (1,243/1,600) and 55.7% branch coverage (323/580) across the backend. Core domain, service and messaging packages reached 81.5% line coverage (653/801) and 60.0% branch coverage (186/310). The service and messaging packages alone reached 83.1% line coverage (487/586). Core line coverage remains below the 85% target.

## Measured local load

Windows 11, 16 logical CPUs, Java 23 executing the Java 21-targeted build, Node 24, and the in-memory profile. The JVM started with 256 MiB and a 1 GiB heap cap. Each row is one six-second publish window plus a 1.5-second WebSocket drain. HTTP latency measures the client round trip. WebSocket throughput includes the drain time. CPU, heap and queue depth are sampled peaks, so short spikes can fall between samples.

| Open sockets | Accepted / attempted | Errors | Accepted publishes/s | Observed WebSocket deliveries/s | HTTP mean / P95 / P99 | Process CPU | JVM heap | Queue depth | Replays across 5 reconnects |
| ---: | ---: | ---: | ---: | ---: | --- | ---: | ---: | ---: | ---: |
| 100 | 150 / 150 | 0% | 25.0 | 197.2 | 60.9 / 239.8 / 399.4 ms | 9.5% | 93.4 MiB | 4 | 75 |
| 500 | 600 / 600 | 0% | 100.0 | 798.3 | 10.9 / 53.5 / 103.2 ms | 18.1% | 193.6 MiB | 1 | 60 |
| 1,000 | 1,199 / 1,199 | 0% | 199.8 | 1,584.5 | 24.9 / 84.1 / 109.5 ms | 20.3% | 249.6 MiB | 0 | 60 |

The first cohort also included JVM and client warmup. These are short localhost measurements using simulated email. They do not measure PostgreSQL mode, SMTP or webhook network latency, multi-instance operation, or sustained capacity.

### Backpressure

With 100 sockets, one worker, one dispatch slot and a target of 150 publishes/s, the client attempted 858 requests during the six-second window. The broker returned 25 successes and 833 HTTP 503 responses. There were no client timeouts. The client observed all 250 realtime deliveries from accepted publications and 15 replays across five reconnects. HTTP mean/P95/P99 were 3,194.3/4,575.9/4,898.0 ms under that offered load, including client-side waiting. A sampled waiting depth of zero is expected when a running task consumes the only available slot.

With four slots and a target of 800 publishes/s, 194 requests returned HTTP 503 and 3,846 exceeded the client deadline. Only eight successful responses were observed. This run was dominated by timeouts. A client timeout does not prove the publication was rolled back, so the result does not establish delivery throughput. Retry the client request with the same idempotency key when the outcome is unknown.

## Scope of the checks

The broker remains single-instance. Consumers need to deduplicate realtime and webhook deliveries. The webhook tests validate destination constraints and signatures locally. There is no live third-party webhook dependency in the test suite. Container and local benchmarks do not establish production capacity. CI and its vulnerability gate require a GitHub runner and have not run for the local changes.
