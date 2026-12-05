# Class diagram

```mermaid
classDiagram
    MessageSubject o-- RealtimeSubscriber
    SubscriberObserver <|.. EmailSubscriber
    SubscriberObserver <|.. RealtimeSubscriber
    Topic "1" -- "*" Subscription
    Subscriber "1" -- "*" Subscription
    Topic "1" -- "*" Message
    Message "1" -- "*" MessageDelivery
    Subscription "1" -- "*" MessageDelivery
    PublisherService --> PublicationStore
    PublisherService --> DispatchQueue
    DispatchQueue --> SchedulingPolicy
    SubscriberService --> MessageSubject
    MessageService --> MessageSubject
    MessageService --> MessageDeliveryRepository
```
