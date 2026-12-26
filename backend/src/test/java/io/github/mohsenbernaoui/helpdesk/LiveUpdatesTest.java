package io.github.mohsenbernaoui.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mohsenbernaoui.helpdesk.config.SecurityConfig;
import io.github.mohsenbernaoui.helpdesk.live.TicketChanged;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

class LiveUpdatesTest extends IntegrationTest {

    @LocalServerPort
    int port;
    @Autowired
    ApplicationEventPublisher events;
    @Autowired
    TransactionTemplate transaction;
    @Autowired
    JwtEncoder encoder;

    private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());

    @AfterEach
    void stop() {
        client.stop();
    }

    @Test
    void refusesAConnectionWithoutAValidToken() {
        assertThatThrownBy(() -> connect(null)).isInstanceOf(ExecutionException.class);
        assertThatThrownBy(() -> connect("not-a-token")).isInstanceOf(ExecutionException.class);
    }

    @Test
    void deliversCommittedChangesAndAlerts() throws Exception {
        var session = connect(agent);
        var tickets = subscribe(session, "/topic/tickets");
        var alerts = subscribe(session, "/topic/alerts");

        create("Live");
        assertThat(tickets.poll(5, TimeUnit.SECONDS)).isNotNull().containsKey("ticketId");

        clock.advance(java.time.Duration.ofMinutes(12));
        scanner.scan();
        assertThat(alerts.poll(5, TimeUnit.SECONDS)).isNotNull().containsEntry("level", "AT_RISK");
    }

    @Test
    void saysNothingAboutAChangeThatRolledBack() throws Exception {
        var tickets = subscribe(connect(agent), "/topic/tickets");

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new TicketChanged(1L));
            status.setRollbackOnly();
        });

        assertThat(tickets.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    void stopsAClientFromForgingAnAlert() throws Exception {
        var alerts = subscribe(connect(agent), "/topic/alerts");
        var attacker = connect(token("ben"));

        attacker.send("/topic/alerts", Map.of("subject", "Fake"));

        assertThat(alerts.poll(1, TimeUnit.SECONDS)).isNull();
        assertThat(attacker.isConnected()).isFalse();
    }

    /** The broker also relays client frames that claim to be MESSAGE, which no STOMP client library sends. */
    @Test
    void stopsASignedInClientFromBroadcastingARawFrame() throws Exception {
        var alerts = subscribe(connect(agent), "/topic/alerts");
        var frames = new LinkedBlockingQueue<String>();
        var socket = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                frames.add(message.getPayload());
            }
        }, "ws://localhost:" + port + "/ws").get(5, TimeUnit.SECONDS);
        socket.sendMessage(new TextMessage("CONNECT\naccept-version:1.2\nAuthorization:Bearer " + token("ben") + "\n\n\0"));
        assertThat(frames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");

        socket.sendMessage(new TextMessage(
                "MESSAGE\ndestination:/topic/alerts\ncontent-type:application/json\n\n{\"subject\":\"Fake\"}\0"));

        assertThat(alerts.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    void closesTheConnectionWhenTheTokenExpires() throws Exception {
        var claims = JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).subject("ann")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(2)).claim("role", "AGENT").build();
        var session = connect(encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue());
        assertThat(session.isConnected()).isTrue();

        Thread.sleep(3500);

        assertThat(session.isConnected()).isFalse();
    }

    private StompSession connect(String token) throws Exception {
        client.setMessageConverter(new JacksonJsonMessageConverter());
        var headers = new StompHeaders();
        if (token != null) {
            headers.add("Authorization", "Bearer " + token);
        }
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                }).get(5, TimeUnit.SECONDS);
    }

    private BlockingQueue<Map<String, Object>> subscribe(StompSession session, String topic) throws InterruptedException {
        var received = new LinkedBlockingQueue<Map<String, Object>>();
        session.subscribe(topic, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((Map<String, Object>) payload);
            }
        });
        // The broker registers subscriptions asynchronously and sends no receipt.
        Thread.sleep(500);
        return received;
    }
}
