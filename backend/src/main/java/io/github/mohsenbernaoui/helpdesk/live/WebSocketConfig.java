package io.github.mohsenbernaoui.helpdesk.live;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Logger log = LoggerFactory.getLogger(WebSocketConfig.class);

    private static final Set<String> TOPICS = Set.of(LiveUpdates.TICKETS, LiveUpdates.ALERTS);

    private final JwtDecoder jwt;
    private final Map<String, WebSocketSession> open = new ConcurrentHashMap<>();
    private final ThreadPoolTaskScheduler scheduler = scheduler();

    public WebSocketConfig(JwtDecoder jwt) {
        this.jwt = jwt;
    }

    private static ThreadPoolTaskScheduler scheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("ws-");
        scheduler.initialize();
        return scheduler;
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                open.put(session.getId(), session);
                super.afterConnectionEstablished(session);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                open.remove(session.getId());
                super.afterConnectionClosed(session, status);
            }
        });
    }

    /** A token is only checked at CONNECT, so the connection must not outlive it. */
    private void closeAt(String sessionId, Instant expiry) {
        scheduler.schedule(() -> {
            var session = open.get(sessionId);
            if (session != null) {
                try {
                    session.close(CloseStatus.POLICY_VIOLATION);
                } catch (IOException e) {
                    log.warn("Could not close an expired connection: {}", e.getMessage());
                }
            }
        }, expiry);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Same-origin only (the default): nginx and the Angular dev server proxy this path.
        registry.addEndpoint("/ws");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic")
                .setHeartbeatValue(new long[] {10_000, 10_000})
                .setTaskScheduler(scheduler);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var stomp = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (stomp == null || stomp.getCommand() == null) {
                    return message;
                }
                StompCommand command = stomp.getCommand();
                if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
                    authenticate(stomp);
                } else if (stomp.getMessageType() == SimpMessageType.MESSAGE) {
                    // Covers SEND and a forged MESSAGE frame alike.
                    // The broker would relay it to everyone, which would let any user fake an alert.
                    throw new MessageDeliveryException("Clients cannot publish messages");
                } else if (command == StompCommand.SUBSCRIBE
                        && (stomp.getUser() == null || !TOPICS.contains(stomp.getDestination()))) {
                    throw new MessageDeliveryException("Subscription refused");
                }
                return message;
            }
        });
    }

    private void authenticate(StompHeaderAccessor stomp) {
        String header = stomp.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Sign in first");
        }
        try {
            var token = jwt.decode(header.substring(7));
            stomp.setUser(new JwtAuthenticationToken(token));
            closeAt(stomp.getSessionId(), token.getExpiresAt());
        } catch (JwtException e) {
            throw new MessageDeliveryException("Sign in first");
        }
    }
}
