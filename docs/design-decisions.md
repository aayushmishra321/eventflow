# Design decisions

- In-memory repositories preserve the simulation's data model and enable a standalone run. Restarting the process clears topics, messages, subscribers and delivery records.
- Topic, subscription, socket-presence and delivery transitions share a lock in this single-process implementation. This keeps unsubscribe, publish and reconnect from interleaving with updates to observer registrations.
- WebSocket sends run during publish or replay. A reconnect can deliver the same message again until the subscriber acknowledges it. A newer socket replaces the observer, so closing an older socket leaves the newer connection active.
- Email runs asynchronously as a best-effort notification. Failed sends and rejected tasks are logged. Email has no acknowledgement or replay.
- Message priority is retained as metadata. Delivery attempts follow publication and reconnect activity.
