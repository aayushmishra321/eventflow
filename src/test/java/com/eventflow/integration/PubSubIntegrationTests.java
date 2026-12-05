package com.eventflow.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PubSubIntegrationTests {
    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void replaysOfflineAndUnacknowledgedMessagesAndStopsAfterUnsubscribe() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            String topic = create(http, "/api/topics", """
                    {"name":"Engineering"}
                    """).path("id").asText();
            String subscriber = create(http, "/api/subscribers", """
                    {"email":"engineer@example.com"}
                    """).path("id").asText();
            String topicPath = "/api/topics/" + topic;
            String subscriptions = topicPath + "/subscriptions";
            String subscribeBody = mapper.writeValueAsString(java.util.Map.of("subscriberId", subscriber));
            create(http, subscriptions, subscribeBody);
            assertEquals(409, request(http, "POST", subscriptions, subscribeBody).statusCode());

            String firstId = create(http, topicPath + "/messages", """
                    {"content":"Offline message","priority":"HIGH"}
                    """).path("id").asText();
            String firstAck = "/api/messages/" + firstId + "/acknowledgements/" + subscriber;
            assertEquals(409, request(http, "PUT", firstAck, null).statusCode());

            var first = new SocketMessages();
            WebSocket firstSocket = connect(http, subscriber, first);
            assertEquals(firstId, receive(first).path("id").asText());
            assertEquals(204, request(http, "PUT", firstAck, null).statusCode());
            assertEquals(204, request(http, "PUT", firstAck, null).statusCode());

            String secondId = create(http, topicPath + "/messages", """
                    {"content":"Live message"}
                    """).path("id").asText();
            assertEquals(secondId, receive(first).path("id").asText());

            var second = new SocketMessages();
            WebSocket secondSocket = connect(http, subscriber, second);
            assertEquals(secondId, receive(second).path("id").asText());
            close(firstSocket, first);
            assertTrue(mapper.readTree(request(http, "GET", "/api/subscribers/" + subscriber, null).body())
                    .path("online").asBoolean());

            assertEquals(204, request(http, "DELETE", subscriptions + "/" + subscriber, null).statusCode());
            create(http, subscriptions, subscribeBody);
            assertEquals(204, request(http, "DELETE", subscriptions + "/" + subscriber, null).statusCode());
            String removedId = create(http, topicPath + "/messages", """
                    {"content":"After unsubscribe"}
                    """).path("id").asText();
            assertEquals(404, request(http, "PUT",
                    "/api/messages/" + removedId + "/acknowledgements/" + subscriber, null).statusCode());
            assertNull(second.received.poll(300, TimeUnit.MILLISECONDS));

            assertEquals(204, request(http, "DELETE", topicPath, null).statusCode());
            assertEquals(409, request(http, "POST", topicPath + "/messages",
                    """
                    {"content":"Inactive topic"}
                    """).statusCode());
            close(secondSocket, second);
        }
    }

    @Test
    void usesTheSameMessageIdForEquivalentPublishRetries() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            String topic = create(http, "/api/topics", """
                    {"name":"Idempotency"}
                    """).path("id").asText();
            var endpoint = URI.create("http://127.0.0.1:" + port + "/api/topics/" + topic + "/messages");
            var builder = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json").header("Idempotency-Key", "demo-key");
            var body = HttpRequest.BodyPublishers.ofString("""
                    {"content":"One logical publication"}
                    """);
            var firstRequest = http.sendAsync(builder.POST(body).build(), HttpResponse.BodyHandlers.ofString());
            var secondRequest = http.sendAsync(builder.POST(body).build(), HttpResponse.BodyHandlers.ofString());
            var first = firstRequest.get(10, TimeUnit.SECONDS);
            var second = secondRequest.get(10, TimeUnit.SECONDS);
            assertEquals(201, first.statusCode());
            assertEquals(201, second.statusCode());
            assertEquals(mapper.readTree(first.body()).path("id"), mapper.readTree(second.body()).path("id"));

            var changed = builder.POST(HttpRequest.BodyPublishers.ofString("""
                    {"content":"Different publication"}
                    """)).build();
            assertEquals(409, http.send(changed, HttpResponse.BodyHandlers.ofString()).statusCode());
        }
    }

    @Test
    void aReplacementSubscriptionReplaysOnlyItsOwnMessages() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            String topicId = create(http, "/api/topics", """
                    {"name":"Subscription history"}
                    """).path("id").asText();
            String subscriberId = create(http, "/api/subscribers", """
                    {"email":"history@example.com"}
                    """).path("id").asText();
            String topic = "/api/topics/" + topicId;
            String subscriptions = topic + "/subscriptions";
            String body = mapper.writeValueAsString(java.util.Map.of("subscriberId", subscriberId));
            var first = create(http, subscriptions, body);
            assertTrue(first.path("active").asBoolean());
            String original = create(http, topic + "/messages", """
                    {"content":"Old subscription"}
                    """).path("id").asText();

            assertEquals(204, request(http, "DELETE", subscriptions + "/" + subscriberId, null).statusCode());
            assertNotEquals(first.path("id").asText(), create(http, subscriptions, body).path("id").asText());
            String current = create(http, topic + "/messages", """
                    {"content":"New subscription"}
                    """).path("id").asText();

            var socketMessages = new SocketMessages();
            WebSocket socket = connect(http, subscriberId, socketMessages);
            try {
                assertEquals(current, receive(socketMessages).path("id").asText());
                assertEquals(409, request(http, "PUT",
                        "/api/messages/" + original + "/acknowledgements/" + subscriberId, null).statusCode());
            } finally {
                close(socket, socketMessages);
            }
        }
    }

    @Test
    void documentsTheRestApiAndServesTheExplorer() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            var schema = request(http, "GET", "/v3/api-docs", null);
            assertEquals(200, schema.statusCode());
            assertTrue(mapper.readTree(schema.body()).path("paths").has("/api/topics/{topicId}/messages"));
            assertEquals(200, request(http, "GET", "/swagger-ui/index.html", null).statusCode());
        }
    }

    @Test
    void servesTheHomepageAtTheRootUrl() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            var response = request(http, "GET", "/", null);
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("<title>EventFlow</title>"));
            assertTrue(response.body().contains("href=\"/actuator/health\""));
            assertTrue(response.body().contains("href=\"/api/topics\""));
        }
    }

    @Test
    void validatesRequestsAndChecksReferencesBeforeSubscribing() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            assertEquals(400, request(http, "POST", "/api/topics", """
                    {"name":" "}
                    """).statusCode());
            assertEquals(400, request(http, "POST", "/api/subscribers", """
                    {"email":"invalid"}
                    """).statusCode());
            assertEquals(404, request(http, "POST", "/api/topics/missing/subscriptions", """
                    {"subscriberId":"missing"}
                    """).statusCode());
            String topic = create(http, "/api/topics", """
                    {"name":"Validation"}
                    """).path("id").asText();
            assertEquals(404, request(http, "POST", "/api/topics/" + topic + "/subscriptions", """
                    {"subscriberId":"missing"}
                    """).statusCode());
        }
    }

    private JsonNode create(HttpClient http, String path, String body) throws Exception {
        var response = request(http, "POST", path, body);
        assertEquals(201, response.statusCode(), response.body());
        return mapper.readTree(response.body());
    }

    private HttpResponse<String> request(HttpClient http, String method, String path, String body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private WebSocket connect(HttpClient http, String subscriber, SocketMessages listener) throws Exception {
        return http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5))
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/messages?subscriberId=" + subscriber), listener)
                .get(5, TimeUnit.SECONDS);
    }

    private JsonNode receive(SocketMessages listener) throws InterruptedException {
        String frame = listener.received.poll(5, TimeUnit.SECONDS);
        assertNotNull(frame, "Expected a WebSocket message");
        return mapper.readTree(frame);
    }

    private void close(WebSocket socket, SocketMessages listener) throws Exception {
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
        listener.closed.get(5, TimeUnit.SECONDS);
    }

    private static class SocketMessages implements WebSocket.Listener {
        private final LinkedBlockingQueue<String> received = new LinkedBlockingQueue<>();
        private final CompletableFuture<Void> closed = new CompletableFuture<>();
        private final StringBuilder partial = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                received.add(partial.toString());
                partial.setLength(0);
            }
            socket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket socket, int status, String reason) {
            closed.complete(null);
            return null;
        }
    }
}
