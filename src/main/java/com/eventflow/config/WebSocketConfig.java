package com.eventflow.config;

import com.eventflow.dto.response.MessageResponse;
import com.eventflow.exception.SubscriberNotFoundException;
import com.eventflow.security.SocketTickets;
import com.eventflow.service.SubscriberService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final SubscriberService subscribers;
    private final ObjectMapper mapper;
    private final SocketTickets tickets;
    private final String[] allowedOrigins;

    public WebSocketConfig(SubscriberService subscribers, ObjectMapper mapper, ObjectProvider<SocketTickets> tickets,
            @Value("${eventflow.auth.allowed-origins:}") String origins) {
        this.subscribers = subscribers;
        this.mapper = mapper;
        this.tickets = tickets.getIfAvailable();
        this.allowedOrigins = Arrays.stream(origins.split(",")).map(String::trim)
                .filter(origin -> !origin.isEmpty()).toArray(String[]::new);
        if (Arrays.stream(allowedOrigins).anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalArgumentException("Configure explicit WebSocket origins");
        }
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var registration = registry.addHandler(new DeliverySocket(), "/ws/messages").setAllowedOrigins(allowedOrigins);
        if (tickets != null) {
            registration.addInterceptors(new TicketHandshake());
        }
    }

    private class TicketHandshake implements HandshakeInterceptor {
        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                WebSocketHandler handler, Map<String, Object> attributes) {
            String rawTicket = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams().getFirst("ticket");
            var subscriber = tickets.consume(rawTicket);
            if (subscriber.isEmpty()) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            attributes.put("authenticatedSubscriber", subscriber.get());
            return true;
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
                Exception exception) {}
    }

    private class DeliverySocket extends TextWebSocketHandler {
        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws IOException {
            if (session.getUri() == null) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            String subscriberId = tickets == null
                    ? UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams().getFirst("subscriberId")
                    : (String) session.getAttributes().get("authenticatedSubscriber");
            if (subscriberId == null || subscriberId.isBlank()) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }

            try {
                session.getAttributes().put("subscriberId", subscriberId);
                subscribers.goOnline(subscriberId, session.getId(), message -> {
                    try {
                        String json = mapper.writeValueAsString(MessageResponse.from(message));
                        synchronized (session) {
                            if (!session.isOpen()) {
                                throw new IOException("WebSocket is closed");
                            }
                            session.sendMessage(new TextMessage(json));
                        }
                    } catch (IOException exception) {
                        throw new UncheckedIOException(exception);
                    }
                });
            } catch (SubscriberNotFoundException exception) {
                session.getAttributes().remove("subscriberId");
                session.close(CloseStatus.POLICY_VIOLATION);
            }
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            String subscriberId = (String) session.getAttributes().get("subscriberId");
            if (subscriberId != null) {
                subscribers.goOffline(subscriberId, session.getId());
            }
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
            session.close(CloseStatus.NOT_ACCEPTABLE);
        }
    }
}
