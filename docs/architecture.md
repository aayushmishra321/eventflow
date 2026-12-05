# Architecture

REST controllers validate request DTOs. Services enforce topic and subscription rules and coordinate delivery. Repository ports have concurrent map-backed implementations by default and JPA-backed adapters in the PostgreSQL profile. Flyway owns the database schema. See the [database diagram](database.md).

```mermaid
flowchart LR
    Client --> REST
    REST --> Publisher
    Publisher --> Store[Publication transaction]
    Store --> Repositories
    Publisher --> Queue[Bounded dispatch queue]
    Queue --> Workers
    Workers --> SMTP
    Workers --> Sockets[WebSocket connections]
    Sockets --> Replay[Unacknowledged replay]
    Replay --> Repositories
```

A call reserves dispatch capacity before committing the message and its realtime delivery records. Workers send after commit. The socket registry maps subscriber IDs to current realtime observers in memory. Reconnect reads unacknowledged delivery records for the current subscription. Email is routed from the recorded recipient list and submitted to a separate bounded executor.

The Spring Boot server provides REST and WebSocket entry points. The console simulation wires the same services with console transports.
