package io.github.mohsenbernaoui.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;
import org.junit.jupiter.api.Test;

class SuggestionApiTest extends IntegrationTest {

    private Response suggest(String token, String subject, String description) throws Exception {
        return send(post("/api/ticket-suggestions"), token, Map.of("subject", subject, "description", description));
    }

    @Test
    void suggestsFromTheWordingAndOnlyToSignedInStaff() throws Exception {
        assertThat(suggest(null, "Password reset", "").status()).isEqualTo(401);

        var body = suggest(agent, "Cannot sign in", "The password reset email never arrives").body();
        assertThat(body.get("category").asString()).isEqualTo("Login problem");
        assertThat(body.get("categoryId").asLong()).isPositive();

        var unknown = suggest(agent, "zzzz", "qqqq").body();
        assertThat(unknown.get("category").isNull()).isTrue();
        assertThat(unknown.get("priority").isNull()).isTrue();
    }

    @Test
    void listsFinishedTicketsWithSharedWordsAndNothingElse() throws Exception {
        long solved = create("Export to CSV drops rows").body().at("/ticket/id").asLong();
        create("Export button is greyed out");
        long unrelated = create("Logo looks blurry").body().at("/ticket/id").asLong();
        status(solved, "IN_PROGRESS", 0);
        status(solved, "RESOLVED", 1);
        status(unrelated, "IN_PROGRESS", 0);
        status(unrelated, "RESOLVED", 1);
        long open = create("The CSV export is missing a row").body().at("/ticket/id").asLong();

        var similar = fetch("/api/tickets/" + open + "/similar", agent).body();

        assertThat(similar.size()).isEqualTo(1);
        assertThat(similar.at("/0/id").asLong()).isEqualTo(solved);
        assertThat(similar.at("/0/category").asString()).isEqualTo("Bug report");
        assertThat(fetch("/api/tickets/999/similar", agent).status()).isEqualTo(404);
    }

    @Test
    void listsAProblemOnceAndIgnoresWordsThatMostTicketsUse() throws Exception {
        resolved("Printer paper jams on every page");
        long newest = resolved("Printer paper jams on every page");
        resolved("Printer logo looks blurry");
        // Enough others that "printer" and the shared description say nothing about which problem this is.
        for (int i = 0; i < 9; i++) {
            create("Printer queue stuck " + i);
        }
        long open = create("Printer paper jams on page one").body().at("/ticket/id").asLong();

        var similar = fetch("/api/tickets/" + open + "/similar", agent).body();

        assertThat(similar.size()).isEqualTo(1);
        assertThat(similar.at("/0/id").asLong()).isEqualTo(newest);
    }

    private long resolved(String subject) throws Exception {
        long id = create(subject).body().at("/ticket/id").asLong();
        status(id, "IN_PROGRESS", 0);
        status(id, "RESOLVED", 1);
        return id;
    }
}
