package io.github.mohsenbernaoui.helpdesk.dashboard;

import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus;
import java.time.Clock;
import java.time.Duration;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DashboardController {

    record PriorityCount(Priority priority, long tickets) {
    }

    /** metPercent is null when nothing was resolved in the period. */
    record Dashboard(long open, long atRisk, long breached, long unassigned, long resolvedLastWeek,
            Integer metPercent, List<PriorityCount> byPriority, Double rating, long ratings) {
    }

    private final TicketRepository tickets;
    private final Clock clock;
    private final JdbcClient db;

    private record Satisfaction(Double average, long count) {
    }

    DashboardController(TicketRepository tickets, JdbcClient db, Clock clock) {
        this.tickets = tickets;
        this.db = db;
        this.clock = clock;
    }

    @GetMapping("/api/dashboard")
    @Transactional(readOnly = true)
    Dashboard dashboard() {
        var active = TicketStatus.ACTIVE;
        Instant weekAgo = clock.instant().minus(Duration.ofDays(7));
        long resolved = tickets.countByResolvedAtAfter(weekAgo);
        long met = tickets.countByResolvedAtAfterAndSlaStateNot(weekAgo, SlaState.BREACHED);
        var counts = tickets.countByPriority(active).stream()
                .collect(Collectors.toMap(TicketRepository.PriorityCount::getPriority,
                        TicketRepository.PriorityCount::getTickets));
        var byPriority = Arrays.stream(Priority.values())
                .sorted((a, b) -> b.compareTo(a))
                .map(p -> new PriorityCount(p, counts.getOrDefault(p, 0L)))
                .toList();
        var satisfaction = db.sql("select avg(score) as average, count(score) as count from ticket_rating where rated_at >= ?")
                .param(Timestamp.from(clock.instant().minus(Duration.ofDays(30))))
                .query((rs, row) -> new Satisfaction(rs.getObject("average") == null ? null
                        : Math.round(rs.getDouble("average") * 10) / 10.0, rs.getLong("count")))
                .single();
        return new Dashboard(
                tickets.countByStatusIn(active),
                tickets.countByStatusInAndSlaState(active, SlaState.AT_RISK),
                tickets.countByStatusInAndSlaState(active, SlaState.BREACHED),
                tickets.countByStatusInAndAssigneeIsNull(active),
                resolved,
                resolved == 0 ? null : (int) Math.floor(100.0 * met / resolved),
                byPriority,
                satisfaction.average(),
                satisfaction.count());
    }
}
