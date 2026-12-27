package io.github.mohsenbernaoui.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CustomerLinkTest extends IntegrationTest {

    private Response comment(long id, String body, boolean internal) throws Exception {
        return send(post("/api/tickets/" + id + "/comments"), agent, Map.of("body", body, "internal", internal));
    }

    private Response reply(String token, String body) throws Exception {
        return send(post("/api/public/tickets/" + token + "/replies"), null, Map.of("body", body));
    }

    private long version(long id) throws Exception {
        return fetch("/api/tickets/" + id, agent).body().get("ticket").get("version").asLong();
    }

    @Test
    void theCustomerSeesRepliesButNeverNotesOrStaffNames() throws Exception {
        var created = create("Login fails").body();
        long id = created.get("ticket").get("id").asLong();
        String token = created.get("customerToken").asString();
        comment(id, "Their password hash looks stale", true);
        comment(id, "We are looking into it", false);

        var page = fetch("/api/public/tickets/" + token, null);

        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body().get("messages")).hasSize(1);
        assertThat(page.body().get("messages").get(0).get("author").asString()).isEqualTo("Support team");
        assertThat(page.body().toString()).doesNotContain("stale", "Ann", "ada@example.com", "Details");
    }

    @Test
    void anAnswerResumesAWaitingTicketAndItsClock() throws Exception {
        var created = create("Login fails").body();
        long id = created.get("ticket").get("id").asLong();
        String token = created.get("customerToken").asString();
        status(id, "IN_PROGRESS", version(id));
        status(id, "WAITING_ON_CUSTOMER", version(id));
        var dueBefore = fetch("/api/tickets/" + id, agent).body().get("ticket").get("resolutionDueAt").asString();
        clock.advance(Duration.ofMinutes(30));

        assertThat(reply(token, "Here is the screenshot").status()).isEqualTo(200);

        var ticket = fetch("/api/tickets/" + id, agent).body();
        assertThat(ticket.get("ticket").get("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(java.time.Instant.parse(ticket.get("ticket").get("resolutionDueAt").asString()))
                .isEqualTo(java.time.Instant.parse(dueBefore).plus(Duration.ofMinutes(30)));
        assertThat(ticket.get("comments").get(0).get("fromCustomer").asBoolean()).isTrue();
        // Writing to us is not us answering them.
        assertThat(ticket.get("ticket").get("firstRespondedAt").isNull()).isTrue();
    }

    @Test
    void closedTicketsWrongLinksAndFloodingAreRefused() throws Exception {
        var created = create("Login fails").body();
        long id = created.get("ticket").get("id").asLong();
        String token = created.get("customerToken").asString();

        assertThat(fetch("/api/public/tickets/not-a-token", null).status()).isEqualTo(404);
        assertThat(reply(token, "  ").status()).isEqualTo(400);
        for (int i = 0; i < 10; i++) {
            assertThat(reply(token, "Any news " + i).status()).isEqualTo(200);
        }
        assertThat(reply(token, "Hello?").status()).isEqualTo(409);

        status(id, "IN_PROGRESS", version(id));
        status(id, "RESOLVED", version(id));
        status(id, "CLOSED", version(id));
        assertThat(reply(token, "One more thing").status()).isEqualTo(409);
    }
}
