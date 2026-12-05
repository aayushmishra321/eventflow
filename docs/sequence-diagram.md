# Publish and reconnect

```mermaid
sequenceDiagram
    participant P as Publisher
    participant A as REST API
    participant Q as Dispatch queue
    participant R as Repositories
    participant W as Worker
    participant S as Subscriber
    P->>A: Publish to active topic
    A->>Q: Reserve capacity
    alt Queue is full
        A-->>P: HTTP 503
    else Capacity available
        A->>R: Commit message and initial realtime records
        A->>Q: Enqueue committed publication
        A-->>P: Return message and ID
        Q->>W: Select a waiting publication
        opt Eligible realtime subscriber is online
            W->>S: Send message
            W->>R: Mark delivered
        end
        W->>W: Submit email notification
    end
    S->>A: Connect or reconnect
    A->>R: Read unacknowledged records for active subscription
    A->>S: Replay eligible messages
    S->>A: Acknowledge by message ID
    A->>R: Mark acknowledged
```
