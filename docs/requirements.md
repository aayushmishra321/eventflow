# Requirements

- Create, list, and deactivate topics.
- Register subscribers and report presence when they open or close a WebSocket connection.
- Subscribe and unsubscribe by topic and subscriber ID. Reject duplicate active subscriptions.
- Publish messages to active topics. Validate incoming bodies and return errors for unknown resources.
- Queue email notifications on publication for each active subscription.
- Record realtime deliveries as pending until sent, and replay unacknowledged deliveries after reconnect.
- Acknowledge a delivered message idempotently for its intended subscriber.
- Run locally as one Spring Boot process with in-memory storage.
