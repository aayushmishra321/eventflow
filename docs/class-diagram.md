# Class diagram

```mermaid
classDiagram
    Topic *-- MessageSubject
    MessageSubject o-- EmailSubscriber
    MessageSubject o-- RealtimeSubscriber
    SubscriberObserver <|.. EmailSubscriber
    SubscriberObserver <|.. RealtimeSubscriber
    Topic "1" -- "*" Subscription
    Subscriber "1" -- "*" Subscription
    Topic "1" -- "*" Message
    Message "1" -- "*" MessageDelivery
    Subscriber "1" -- "*" MessageDelivery
    PublisherService --> MessageService
    SubscriberService --> MessageService
    MessageService --> MessageDeliveryRepository
```
