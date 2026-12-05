package com.eventflow.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("secure")
class SecurityIntegrationTests {
    private static final String SCRAPE_TOKEN = java.util.UUID.randomUUID().toString();
    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private JwtEncoder encoder;

    @DynamicPropertySource
    static void configureKey(DynamicPropertyRegistry properties) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String secret = Base64.getEncoder().encodeToString(key);
        properties.add("EVENTFLOW_JWT_SECRET", () -> secret);
        properties.add("EVENTFLOW_METRICS_TOKEN", () -> SCRAPE_TOKEN);
    }

    @Test
    void separatesOwnershipAndRotatesThenRevokesRefreshGrants() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var owner = register(client, "owner@example.com", "PUBLISHER");
            var other = register(client, "other@example.com", "PUBLISHER");
            var viewer = register(client, "viewer@example.com", "SUBSCRIBER");
            assertEquals(401, send(client, "GET", "/api/topics", null, null).statusCode());
            assertEquals(403, send(client, "POST", "/api/auth/register", null, credentials("admin@example.com", "ADMIN")).statusCode());

            var topic = expect(send(client, "POST", "/api/topics", access(owner), Map.of("name", "Protected")), 201);
            String topicPath = "/api/topics/" + topic.path("id").asText();
            assertEquals(403, send(client, "POST", topicPath + "/messages", access(other), Map.of("content", "Blocked")).statusCode());
            assertEquals(403, send(client, "POST", topicPath + "/messages", access(viewer), Map.of("content", "Blocked")).statusCode());
            assertEquals(201, send(client, "POST", topicPath + "/messages", access(owner), Map.of("content", "Allowed")).statusCode());
            assertEquals(403, send(client, "PUT", "/api/messages/message/acknowledgements/other-id", access(viewer), null).statusCode());
            assertEquals(403, send(client, "GET", "/api/deliveries/dead-letter", access(viewer), null).statusCode());
            assertEquals(403, send(client, "GET", "/api/system", access(viewer), null).statusCode());
            assertEquals(403, send(client, "GET", "/actuator/prometheus", access(viewer), null).statusCode());
            var metrics = send(client, "GET", "/actuator/prometheus", SCRAPE_TOKEN, null);
            assertEquals(200, metrics.statusCode());
            assertTrue(metrics.body().contains("eventflow_dispatch_queue_depth"));

            var refreshBody = Map.of("refreshToken", owner.path("refreshToken").asText());
            var rotated = expect(send(client, "POST", "/api/auth/refresh", null, refreshBody), 200);
            assertEquals(401, send(client, "POST", "/api/auth/refresh", null, refreshBody).statusCode());
            var replacement = Map.of("refreshToken", rotated.path("refreshToken").asText());
            assertEquals(204, send(client, "POST", "/api/auth/logout", null, replacement).statusCode());
            assertEquals(401, send(client, "POST", "/api/auth/refresh", null, replacement).statusCode());
        }
    }

    @Test
    void requiresAShortLivedOneUseSocketTicketAndRejectsInvalidJwt() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            var viewer = register(client, "socket@example.com", "SUBSCRIBER");
            var subscriber = expect(send(client, "POST", "/api/subscribers", access(viewer),
                    Map.of("email", "socket@example.com")), 201);
            String subscriberId = subscriber.path("id").asText();
            assertRejectedSocket(client, "subscriberId=" + subscriberId);
            assertEquals(401, send(client, "GET", "/api/topics", "broken.jwt.value", null).statusCode());
            var expiredClaims = JwtClaimsSet.builder().issuer("eventflow").subject(subscriberId)
                    .issuedAt(Instant.now().minusSeconds(120)).expiresAt(Instant.now().minusSeconds(60))
                    .audience(List.of("eventflow-api")).claim("roles", List.of("SUBSCRIBER")).build();
            var expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), expiredClaims));
            assertEquals(401, send(client, "GET", "/api/topics", expired.getTokenValue(), null).statusCode());

            String ticket = expect(send(client, "POST", "/api/auth/socket-ticket", access(viewer), null), 200)
                    .path("ticket").asText();
            var socket = client.newWebSocketBuilder().buildAsync(ws("ticket=" + ticket), new WebSocket.Listener() {})
                    .get(5, TimeUnit.SECONDS);
            try {
                assertRejectedSocket(client, "ticket=" + ticket);
            } finally {
                socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
            }
        }
    }

    private void assertRejectedSocket(HttpClient client, String query) {
        var error = assertThrows(ExecutionException.class,
                () -> client.newWebSocketBuilder().buildAsync(ws(query), new WebSocket.Listener() {}).get(5, TimeUnit.SECONDS));
        var handshake = assertInstanceOf(WebSocketHandshakeException.class, error.getCause());
        assertEquals(401, handshake.getResponse().statusCode());
    }

    private URI ws(String query) {
        return URI.create("ws://127.0.0.1:" + port + "/ws/messages?" + query);
    }

    private JsonNode register(HttpClient client, String email, String role) throws Exception {
        expect(send(client, "POST", "/api/auth/register", null, credentials(email, role)), 201);
        return expect(send(client, "POST", "/api/auth/login", null,
                Map.of("email", email, "password", testPassword())), 200);
    }

    private Map<String, String> credentials(String email, String role) {
        return Map.of("email", email, "password", testPassword(), "role", role);
    }

    private String testPassword() {
        return "integration-" + port + "-password";
    }

    private String access(JsonNode tokens) {
        return tokens.path("accessToken").asText();
    }

    private JsonNode expect(HttpResponse<String> response, int status) {
        assertEquals(status, response.statusCode());
        return mapper.readTree(response.body());
    }

    private HttpResponse<String> send(HttpClient client, String method, String path, String token, Map<String, String> body)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
