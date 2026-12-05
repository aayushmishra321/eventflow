# PostgreSQL schema

Flyway owns schema changes in the PostgreSQL profile. Hibernate validates the mappings at startup. Repository ports use the domain types, and HTTP controllers return response DTOs.

```mermaid
erDiagram
    TOPICS ||--o{ SUBSCRIPTIONS : "accepts subscriptions"
    SUBSCRIBERS ||--o{ SUBSCRIPTIONS : subscribes
    TOPICS ||--o{ MESSAGES : contains
    MESSAGES ||--o{ MESSAGE_DELIVERIES : "creates deliveries"
    SUBSCRIPTIONS ||--o{ MESSAGE_DELIVERIES : receives
    SUBSCRIBERS ||--o{ MESSAGE_DELIVERIES : acknowledges

    TOPICS {
        varchar id PK
        varchar name
        boolean is_active
        bigint created_at
    }
    SUBSCRIBERS {
        varchar id PK
        varchar email
        bigint last_heartbeat
    }
    SUBSCRIPTIONS {
        varchar id PK
        varchar topic_id FK
        varchar subscriber_id FK
        boolean is_active
    }
    MESSAGES {
        varchar id PK
        varchar topic_id FK
        varchar content
        varchar priority
        bigint published_at
    }
    MESSAGE_DELIVERIES {
        varchar id PK
        varchar message_id FK
        varchar subscriber_id FK
        varchar subscription_id FK
        varchar channel
        varchar status
        bigint acknowledged_at
    }
```

The active-subscription partial unique index allows a subscriber to rejoin a topic while preserving the original subscription history. The delivery uniqueness constraint enforces one delivery per message, subscriber and channel. A composite foreign key ties each delivery to its original subscriber and subscription.

Publishing stores the message and its initial realtime deliveries in one transaction. Realtime and email sending begin after commit. Acknowledgements use a conditional update so repeats preserve the first acknowledgement timestamp. Live sockets are process-local and reconnect after a restart.
