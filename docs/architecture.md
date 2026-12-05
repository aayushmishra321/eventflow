# Architecture

The REST controllers validate request DTOs and return API responses. Services enforce topic and subscription rules, coordinate subscriber presence, and manage the delivery lifecycle. The repository interfaces have concurrent, map-backed implementations.

Each topic owns a `MessageSubject` with email and realtime observers keyed by subscriber ID. A socket connection installs a realtime observer on the subscriber's active topics. The service stores realtime delivery records before attempting to send. Email observers submit work to a bounded executor and use SMTP when configured.

The Spring Boot server exposes REST and WebSocket entry points. `PubSubSimulation` also wires the same core services with console transports for a standalone demonstration.
