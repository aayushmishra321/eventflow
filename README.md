# EventFlow

EventFlow is a single-instance Java 21 publish/subscribe broker. Publishers submit a message once. EventFlow determines its recipients, records delivery work, and dispatches it over WebSocket, SMTP, or a signed webhook.

When a client disconnects or a transport fails, a publisher needs to know the message was accepted independently of the delivery result. EventFlow uses a publication transaction, a bounded priority dispatcher, and durable delivery records in its PostgreSQL profile. Consumers can replay and acknowledge realtime deliveries after reconnect.

## What it supports

| Area | Features |
| --- | --- |
| Publishing | Topic ownership, optional message TTL and correlation ID, idempotency keys, priority scheduling and backpressure |
| Routing | Broadcast by default, content filters, optional consumer groups, and stable group assignment across retries |
| Delivery | Realtime WebSocket replay, SMTP, signed HTTPS webhook, persisted leases and retry schedules, and dead-letter inspection and retry |
| Security | BCrypt accounts, JWT access tokens, rotating refresh grants, role and resource checks, one-use WebSocket tickets, CORS and rate limiting |
| Operations | React console, delivery history, presence, Actuator, Micrometer, Prometheus, Grafana, and OpenAPI exploration |

The design favors recoverability, bounded work and predictable behavior on one instance. Realtime delivery is at least once for eligible retained messages. Clients deduplicate by message ID. Work can finish out of order when workers run concurrently or retry delivery.

## Architecture

```mermaid
flowchart LR
    UI[React console] --> API[REST and auth]
    API --> Verify[Role and ownership checks]
    Verify --> Store[Publish transaction]
    Store --> DB[(PostgreSQL or memory repositories)]
    Store --> Q[Bounded priority queue]
    DB --> Recovery[Retry and recovery workers]
    Recovery --> Q
    Q --> RT[WebSocket observers]
    Q --> SMTP[SMTP adapter]
    Q --> Hook[Signed HTTPS adapter]
    DB --> Metrics[Micrometer and Actuator]
    Metrics --> P[Prometheus]
    P --> G[Grafana]
```

The project uses Spring Boot 4.2, Maven, Spring Data JPA infrastructure with JPA repository adapters, Flyway, Spring Security, React, TypeScript and Vite. The repository pattern separates services from storage. Observer routes events to active sockets. Strategy selects queued work. Delivery adapters isolate transport behavior. Producers reserve capacity and commit data, while workers claim and process it independently.

- [Requirements](docs/requirements.md) and [phased upgrade audit](docs/upgrade-plan.md)
- [Architecture](docs/architecture.md), [UML classes](docs/class-diagram.md), and [database ER diagram](docs/database.md)
- [Publish sequence](docs/sequence-diagram.md), [retry and dead-letter flow](docs/delivery.md), and [authentication flow](docs/security.md)
- [Concurrency and ordering](docs/concurrency.md), [routing and retention](docs/broker.md), and [design decisions](docs/design-decisions.md)
- [Monitoring and metric definitions](docs/monitoring.md)

## Start the complete stack

1. Copy `.env.example` to `.env`. Set a database password, a separate Grafana password, a random metrics token of at least 32 characters, and a Base64 JWT secret containing at least 32 random bytes. Set both admin bootstrap fields if you want to inspect all queues in the dashboard. Keep this file local and ignored.
2. Run `docker compose up --build`.
3. Open the broker console at `http://127.0.0.1:8080/dashboard/index.html`. Grafana is at `http://127.0.0.1:3000/`. Sign in as `admin` with the Grafana password you configured.

Compose enables PostgreSQL and authentication, keeps PostgreSQL and Grafana data on named volumes, and publishes the app and Grafana on localhost. Prometheus scrapes over the private Compose network with its separate token. PostgreSQL credentials, authentication keys, Grafana passwords, and optional webhook or SMTP credentials come from environment variables.

For a fresh set of JWT or metric credentials, use a local cryptographic random generator. In PowerShell:

```powershell
$key = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($key)
[Convert]::ToBase64String($key)
$rng.Dispose()
```

Generate independent values for each secret. The default Docker configuration suits a local portfolio demo. Use TLS/WSS and an appropriately configured reverse proxy before exposing an instance.

## Run the local demo without Docker

Run `mvn spring-boot:run` with Java 21 and Maven. The default mode has no authentication, binds to localhost, and clears state on restart. Open `http://127.0.0.1:8080/` for API and health links.

Build the console with Node 24:

```powershell
Set-Location frontend
npm ci
npm run build
```

Restart Maven from the repository root to serve the built console at `/dashboard/index.html`. During frontend development, use `npm run dev` while Maven runs on port 8080. To use an existing PostgreSQL database, activate the `postgres` profile and configure `EVENTFLOW_DB_URL`, `EVENTFLOW_DB_USER`, and `EVENTFLOW_DB_PASSWORD`. Activate `secure` and set `EVENTFLOW_JWT_SECRET` for authenticated local testing.

You can also run the command-line simulation after `mvn package`:

```powershell
java "-Dloader.main=com.eventflow.main.PubSubSimulation" -cp target/eventflow-0.0.1-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher
```

## Demo workflow

1. In secure mode, register a publisher account and a separate subscriber account. Sign in as publisher, create a topic, and note its name.
2. Sign in as the subscriber, register the subscriber profile with the account email, select the topic, and subscribe. Leave the WebSocket disconnected.
3. Sign in as the publisher and publish a message. Then sign in as the subscriber and click **Connect** to receive the replay. The subscriber can acknowledge it in the stream.
4. Sign in as the admin to follow the dispatch queue, connection count, delivery status, retries and dead-letter entries. In local demo mode, the same console can manage all of these operations in one session.

## REST and WebSocket

Swagger UI is available at `/swagger-ui.html` in local demo mode. The OpenAPI JSON is at `/v3/api-docs`. Turn on `EVENTFLOW_DOCS_ENABLED=true` if you want to expose the explorer in the secure profile. Protected calls still require a bearer token. [Springdoc compatibility matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot)

| Method and path | Purpose |
| --- | --- |
| `POST /api/auth/register`, `/login`, `/refresh`, `/logout` | Secure-profile credentials and refresh grants |
| `GET /api/topics`, `POST /api/topics`, `DELETE /api/topics/{topicId}` | List, create and deactivate topics |
| `POST /api/subscribers`, `GET /api/subscribers/{subscriberId}` | Register or read subscriber presence |
| `POST /api/topics/{topicId}/subscriptions` | Subscribe with optional group, filter and webhook settings |
| `POST /api/topics/{topicId}/messages` | Publish with priority and optional TTL, correlation ID, and `Idempotency-Key` header |
| `POST /api/auth/socket-ticket` | Mint a short-lived, one-use ticket for the authenticated subscriber |
| `PUT /api/messages/{messageId}/acknowledgements/{subscriberId}` | Acknowledge a received message |
| `GET /api/deliveries/history`, `GET /api/deliveries/dead-letter` | Read paginated delivery records |
| `POST /api/deliveries/dead-letter/{deliveryId}/retry` | Reset a terminal delivery's attempt budget |
| `GET /api/system`, `GET /actuator/health` | Queue and throughput snapshot, application health |

Open `ws://127.0.0.1:8080/ws/messages?subscriberId=<id>` in demo mode or `/ws/messages?ticket=<ticket>` in secure mode. Use WSS on a TLS deployment. Realtime frames carry the same message ID and correlation ID as the HTTP response. Send acknowledgements through REST.

Without `SPRING_MAIL_HOST`, the email adapter logs simulated sends. SMTP configuration uses standard `SPRING_MAIL_*` environment settings. To configure signed webhook notifications, see the [webhook destination and signature contract](docs/broker.md#webhooks).

## Validation and trade-offs

- Run `mvn verify` to execute the Java tests and generate the JaCoCo report in `target/site/jacoco`. The PostgreSQL test uses Testcontainers and runs when Docker is available.
- Run `npm run lint`, `npm test` and `npm run build` from `frontend` for the browser console. GitHub Actions defines backend, frontend, Docker build and vulnerability scanning jobs.
- See [validation and measured results](docs/validation.md) for coverage, the load test environment and the benchmark results.

The dispatcher is single-instance. Consumer groups keep affinity to the originally assigned subscriber and do not fail over to another member. Expiration bounds persisted history only where retention or TTL is configured. Authorization is optional for the local demo, and the secure profile is required when other clients can reach the service. SMTP and webhook acceptances can be repeated if a process stops after the transport accepts a message and before the result is recorded. Future work includes cross-instance placement, long-running soak tests, and managed secret rotation.
