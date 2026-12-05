# EventFlow

EventFlow is an in-memory publish/subscribe service built with Java 21 and Spring Boot. It delivers messages over WebSocket and can notify subscribers by email.

## Run locally

```powershell
mvn test
mvn spring-boot:run
```

Use Maven 3.9 and JDK 21 or newer. With Docker, use `docker compose up --build`. The EventFlow homepage is available at `http://127.0.0.1:8080`, with health at `/actuator/health`.

Run the standalone simulation with the packaged JAR.

```powershell
mvn package
java "-Dloader.main=com.eventflow.main.PubSubSimulation" -cp target/eventflow-0.0.1-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher
```

## Publish a message

1. Send `POST /api/topics` with `{"name":"Engineering"}` and save the returned topic ID.
2. Send `POST /api/subscribers` with `{"email":"alice@example.com"}` and save the returned subscriber ID.
3. Send `POST /api/topics/{topicId}/subscriptions` with `{"subscriberId":"<subscriberId>"}`.
4. Open `ws://127.0.0.1:8080/ws/messages?subscriberId=<subscriberId>` with a WebSocket client.
5. Send `POST /api/topics/{topicId}/messages` with `{"content":"Build complete","priority":"HIGH"}`. The socket receives a JSON message with the same ID as the HTTP response. Priority is optional and defaults to `MEDIUM`.
6. Send `PUT /api/messages/{messageId}/acknowledgements/{subscriberId}` to acknowledge the WebSocket delivery.

Use `Content-Type: application/json` for requests with a JSON body. Read topics with `GET /api/topics` and subscriber presence with `GET /api/subscribers/{subscriberId}`. Unsubscribe with `DELETE /api/topics/{topicId}/subscriptions/{subscriberId}`. Deactivate a topic with `DELETE /api/topics/{topicId}`.

A subscriber can reconnect to receive pending and previously sent but unacknowledged messages for active subscriptions on active topics. Use the message ID to deduplicate replays.

## Email and deployment

The default email transport logs simulated sends. Set `SPRING_MAIL_HOST` and `EVENTFLOW_MAIL_FROM` to enable SMTP. Set `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, and the relevant `spring.mail.properties.mail.smtp.*` options as required by your SMTP server.

This is a trusted local demo. Subscriber IDs associate sockets and acknowledgements with subscribers. The app has no authentication, and in-memory state is cleared on restart.

See [requirements](docs/requirements.md), [architecture](docs/architecture.md), [delivery sequence](docs/sequence-diagram.md), [class diagram](docs/class-diagram.md), and [design decisions](docs/design-decisions.md).
