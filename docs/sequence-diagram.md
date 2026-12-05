# Publish and reconnect

```mermaid
sequenceDiagram
    participant P as Publisher
    participant A as EventFlow
    participant R as Repositories
    participant E as Email executor
    participant S as Subscriber
    P->>A: Publish to active topic
    A->>R: Save message and pending realtime deliveries
    opt Active WebSocket
        A->>S: Send message
        A->>R: Mark delivered
    end
    A->>E: Enqueue email for active subscriptions
    A-->>P: Return message and ID
    S->>A: Connect or reconnect
    A->>R: Read unacknowledged deliveries
    A->>S: Replay eligible messages
    S->>A: Acknowledge by message ID
    A->>R: Mark acknowledged
```
