package io.github.mohsenbernaoui.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RatingAndReportTest extends IntegrationTest {

    private long resolved(String subject) throws Exception {
        long id = create(subject).body().at("/ticket/id").asLong();
        status(id, "IN_PROGRESS", 0);
        long version = fetch("/api/tickets/" + id, agent).body().at("/ticket/version").asLong();
        assertThat(status(id, "RESOLVED", version).status()).isEqualTo(200);
        return id;
    }

    private String linkToken(long id) throws Exception {
        return fetch("/api/tickets/" + id, agent).body().at("/rating/token").asString();
    }

    private int rate(String token, int score) throws Exception {
        return send(post("/api/public/ratings/" + token), null, Map.of("score", score)).status();
    }

    @Test
    void aCustomerRatesOnceThroughTheLinkWithoutSigningIn() throws Exception {
        long id = resolved("Printer");
        String token = linkToken(id);
        assertThat(token).hasSize(43);

        var page = send(get("/api/public/ratings/" + token), null, null);
        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body().at("/subject").asString()).isEqualTo("Printer");

        assertThat(rate(token, 6)).isEqualTo(400);
        assertThat(rate(token, 4)).isEqualTo(204);
        assertThat(rate(token, 1)).isEqualTo(409);

        assertThat(fetch("/api/tickets/" + id, agent).body().at("/rating/score").asInt()).isEqualTo(4);
        var dashboard = fetch("/api/dashboard", agent).body();
        assertThat(dashboard.at("/rating").asDouble()).isEqualTo(4.0);
        assertThat(dashboard.at("/ratings").asInt()).isEqualTo(1);
    }

    @Test
    void anUnknownLinkShowsNothingAndAReopenedTicketCannotBeRated() throws Exception {
        assertThat(send(get("/api/public/ratings/not-a-real-token"), null, null).status()).isEqualTo(404);

        long id = resolved("Again");
        String token = linkToken(id);
        long version = fetch("/api/tickets/" + id, agent).body().at("/ticket/version").asLong();
        status(id, "IN_PROGRESS", version);

        assertThat(rate(token, 5)).isEqualTo(409);
        // Resolving a second time keeps the same link.
        version = fetch("/api/tickets/" + id, agent).body().at("/ticket/version").asLong();
        status(id, "RESOLVED", version);
        assertThat(linkToken(id)).isEqualTo(token);
    }

    @Test
    void theTrendCountsMetAndMissedPerDay() throws Exception {
        resolved("In time");
        long late = create("Late").body().at("/ticket/id").asLong();
        clock.advance(Duration.ofMinutes(300));
        agent = token("ann");
        status(late, "IN_PROGRESS", 0);
        long version = fetch("/api/tickets/" + late, agent).body().at("/ticket/version").asLong();
        status(late, "RESOLVED", version);

        var days = fetch("/api/reports/sla", agent).body();
        assertThat(days.size()).isEqualTo(30);
        long met = 0;
        long missed = 0;
        for (var day : days) {
            met += day.at("/met").asLong();
            missed += day.at("/missed").asLong();
        }
        assertThat(met).isEqualTo(1);
        assertThat(missed).isEqualTo(1);
    }

    @Test
    void onlyASupervisorExportsAndSpreadsheetFormulasAreDefused() throws Exception {
        resolved("=HYPERLINK(\"http://example.com\")");

        assertThat(fetch("/api/reports/sla.csv", agent).status()).isEqualTo(403);

        String csv = mvc.perform(get("/api/reports/sla.csv").header("Authorization", "Bearer " + token("boss")))
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("\"'=HYPERLINK(\"\"http://example.com\"\")\"").contains(",Met,");
    }
}
