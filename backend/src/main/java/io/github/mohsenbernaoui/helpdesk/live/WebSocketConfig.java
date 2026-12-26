package io.github.mohsenbernaoui.helpdesk.live;

import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Set<String> TOPICS = Set.of(LiveUpdates.TICKETS, LiveUpdates.ALERTS);

    private final JwtDecoder jwt;

    public WebSocketConfig(JwtDecoder jwt) {
        this.jwt = jwt;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Same-origin only (the default): nginx and the Angular dev server proxy this path.
        registry.addEndpoint("/ws");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        var heartbeats = new ThreadPoolTaskScheduler();
        heartbeats.setPoolSize(1);
        heartbeats.setThreadNamePrefix("ws-heartbeat-");
        heartbeats.initialize();
        registry.enableSimpleBroker("/topic")
                .setHeartbeatValue(new long[] {10_000, 10_000})
                .setTaskScheduler(heartbeats);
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
                } else if (command == StompCommand.SEND) {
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
            stomp.setUser(new JwtAuthenticationToken(jwt.decode(header.substring(7))));
        } catch (JwtException e) {
            throw new MessageDeliveryException("Sign in first");
        }
    }
}
