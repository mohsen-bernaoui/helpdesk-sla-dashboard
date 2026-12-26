package io.github.mohsenbernaoui.helpdesk;

import io.github.mohsenbernaoui.helpdesk.sla.SlaPolicy;
import io.github.mohsenbernaoui.helpdesk.ticket.Category;
import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import io.github.mohsenbernaoui.helpdesk.ticket.Team;
import io.github.mohsenbernaoui.helpdesk.ticket.Ticket;
import java.time.Instant;
import org.springframework.test.util.ReflectionTestUtils;

public final class Fixtures {

    public static final Instant OPENED = Instant.parse("2026-03-02T09:00:00Z");

    private Fixtures() {
    }

    /** An urgent ticket: first response due after 60 minutes, resolution after 240. */
    public static Ticket ticket() {
        var category = new Category("Bug report", new Team(1L, "Technical"));
        var ticket = Ticket.open("Broken", "It is broken.", "Ada", "ada@example.com", Priority.URGENT, category,
                new SlaPolicy(Priority.URGENT, 60, 240), OPENED);
        ReflectionTestUtils.setField(ticket, "id", 7L);
        return ticket;
    }

    public static Instant minutes(long afterOpening) {
        return OPENED.plusSeconds(afterOpening * 60);
    }
}
