package io.github.mohsenbernaoui.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class TicketApiTest extends IntegrationTest {

    @Test
    void rejectsMissingWrongAndAlteredCredentials() throws Exception {
        assertThat(fetch("/api/tickets", null).status()).isEqualTo(401);
        assertThat(fetch("/api/tickets", agent.substring(0, agent.length() - 3) + "abc").status()).isEqualTo(401);
        assertThat(send(post("/api/auth/login"), null, Map.of("username", "ann", "password", "nope")).status())
                .isEqualTo(401);
        assertThat(send(post("/api/auth/login"), null, Map.of("username", "ghost", "password", "nope")).status())
                .isEqualTo(401);
    }

    @Test
    void onlyASupervisorMayReassignOrChangeTargets() throws Exception {
        long id = create("One").body().at("/ticket/id").asLong();
        var targets = Map.of("firstResponseMinutes", 30, "resolutionMinutes", 60);

        assertThat(send(put("/api/sla-policies/URGENT"), agent, targets).status()).isEqualTo(403);
        assertThat(send(put("/api/tickets/" + id + "/assignee"), agent, Map.of("version", 0)).status()).isEqualTo(403);
        assertThat(fetch("/api/users/agents", agent).status()).isEqualTo(403);
        assertThat(send(put("/api/sla-policies/URGENT"), supervisor, targets).status()).isEqualTo(200);
    }

    @Test
    void validatesInput() throws Exception {
        var response = send(post("/api/tickets"), agent, Map.of("subject", " ", "customerEmail", "nope"));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("errors").propertyNames())
                .contains("subject", "description", "customerEmail", "priority", "categoryId");
        var reversed = Map.of("firstResponseMinutes", 60, "resolutionMinutes", 30);
        assertThat(send(put("/api/sla-policies/URGENT"), supervisor, reversed).status()).isEqualTo(400);
    }

    @Test
    void refusesAStaleUpdateAndAnIllegalMove() throws Exception {
        long id = create("One").body().at("/ticket/id").asLong();

        var started = status(id, "IN_PROGRESS", 0);
        assertThat(started.status()).isEqualTo(200);
        assertThat(started.body().at("/ticket/version").asLong()).isEqualTo(1);

        var stale = status(id, "RESOLVED", 0);
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.body().get("detail").asString()).contains("Someone else changed this ticket");
        assertThat(status(id, "CLOSED", 1).status()).isEqualTo(409);
        assertThat(status(999, "CLOSED", 0).status()).isEqualTo(404);
    }

    @Test
    void spreadsTicketsThatArriveTogetherAcrossTheTeam() throws Exception {
        var requests = new ArrayList<Callable<Integer>>();
        for (int i = 0; i < 8; i++) {
            requests.add(() -> create("Parallel").status());
        }
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var result : pool.invokeAll(requests)) {
                assertThat(result.get()).isEqualTo(201);
            }
        }

        List<Integer> perAgent = jdbc.queryForList(
                "select count(*)::int from ticket group by assignee_id", Integer.class);
        assertThat(perAgent).containsExactly(4, 4);
    }

    @Test
    void servesTheQueueFromRedisUntilSomethingChanges() throws Exception {
        long id = create("Original").body().at("/ticket/id").asLong();
        assertThat(fetch("/api/tickets", agent).body().at("/items/0/subject").asString()).isEqualTo("Original");

        // A change behind the application's back is not seen: the page came from the cache.
        jdbc.update("update ticket set subject = 'Edited in SQL'");
        assertThat(fetch("/api/tickets", agent).body().at("/items/0/subject").asString()).isEqualTo("Original");

        // A change through the API is visible on the very next read.
        status(id, "IN_PROGRESS", 0);
        assertThat(fetch("/api/tickets", agent).body().at("/items/0/status").asString()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void raisesEachAlertOnceEvenWhenScansOverlap() throws Exception {
        create("Slow one");
        clock.advance(Duration.ofMinutes(12));
        try (var pool = Executors.newFixedThreadPool(4)) {
            pool.invokeAll(List.<Callable<Object>>of(this::scan, this::scan, this::scan, this::scan));
        }
        scan();
        assertThat(count("select count(*) from sla_alert where level = 'AT_RISK'")).isEqualTo(1);

        clock.advance(Duration.ofMinutes(5));
        scan();
        scan();
        assertThat(count("select count(*) from sla_alert where level = 'BREACHED'")).isEqualTo(1);
        assertThat(fetch("/api/dashboard", agent).body().get("breached").asInt()).isEqualTo(1);
        assertThat(fetch("/api/tickets?sla=BREACHED", agent).body().get("total").asInt()).isEqualTo(1);
    }

    private Object scan() {
        scanner.scan();
        return null;
    }

    @Test
    void aBackgroundScanDoesNotMakeAnOpenEditStale() throws Exception {
        long id = create("One").body().at("/ticket/id").asLong();
        clock.advance(Duration.ofMinutes(12));
        scanner.scan();

        assertThat(status(id, "IN_PROGRESS", 0).status()).isEqualTo(200);
    }

    @Test
    void keepsAMissedDeadlineThatNoScanSaw() throws Exception {
        long id = create("One").body().at("/ticket/id").asLong();
        status(id, "IN_PROGRESS", 0);
        clock.advance(Duration.ofMinutes(16));

        send(post("/api/tickets/" + id + "/comments"), agent, Map.of("body", "Sorry for the delay", "internal", false));

        assertThat(count("select count(*) from sla_alert where clock = 'FIRST_RESPONSE' and level = 'BREACHED'"))
                .isEqualTo(1);
    }
}
