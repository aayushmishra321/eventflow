package com.eventflow.config;

import com.eventflow.dto.response.MessageResponse;
import com.eventflow.exception.SubscriberNotFoundException;
import com.eventflow.service.SubscriberService;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final SubscriberService subscribers;
    private final ObjectMapper mapper;

    public WebSocketConfig(SubscriberService subscribers, ObjectMapper mapper) {
        this.subscribers = subscribers;
        this.mapper = mapper;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new DeliverySocket(), "/ws/messages");
    }

    private class DeliverySocket extends TextWebSocketHandler {
        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws IOException {
            if (session.getUri() == null) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }
            String subscriberId = UriComponentsBuilder.fromUri(session.getUri()).build()
                    .getQueryParams().getFirst("subscriberId");
            if (subscriberId == null || subscriberId.isBlank()) {
                session.close(CloseStatus.POLICY_VIOLATION);
                return;
            }

            try {
                session.getAttributes().put("subscriberId", subscriberId);
                subscribers.goOnline(subscriberId, session.getId(), message -> {
                    try {
                        session.sendMessage(new TextMessage(mapper.writeValueAsString(MessageResponse.from(message))));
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
