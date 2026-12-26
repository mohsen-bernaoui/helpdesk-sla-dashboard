package io.github.mohsenbernaoui.helpdesk.sla;

import io.github.mohsenbernaoui.helpdesk.ticket.Ticket;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * The SLA rules. Callers hold the ticket's row lock. A new alert is published as an event,
 * which is delivered only if the surrounding transaction commits.
 */
@Component
public class SlaMonitor {

    private final SlaAlertRepository alerts;
    private final ApplicationEventPublisher events;

    public SlaMonitor(SlaAlertRepository alerts, ApplicationEventPublisher events) {
        this.alerts = alerts;
        this.events = events;
    }

    /** Call before a change that stops a clock, so a miss between two scans is still recorded. */
    public void recordBreaches(Ticket ticket, Instant now) {
        for (SlaClock clock : SlaClock.values()) {
            if (ticket.isRunning(clock) && now.isAfter(ticket.dueAt(clock))) {
                raise(ticket, clock, AlertLevel.BREACHED, now);
            }
        }
    }

    /** Raises whatever is due, then works out the ticket's SLA state and when to look again. */
    public void refresh(Ticket ticket, Instant now) {
        recordBreaches(ticket, now);
        for (SlaClock clock : SlaClock.values()) {
            if (ticket.isRunning(clock) && !now.isAfter(ticket.dueAt(clock)) && !now.isBefore(ticket.atRiskAt(clock))) {
                raise(ticket, clock, AlertLevel.AT_RISK, now);
            }
        }

        List<SlaAlert> raised = alerts.findByTicketId(ticket.getId());
        boolean breached = raised.stream().anyMatch(a -> a.getLevel() == AlertLevel.BREACHED);
        boolean atRisk = raised.stream()
                .anyMatch(a -> a.getLevel() == AlertLevel.AT_RISK && ticket.isRunning(a.getClock()));
        SlaState state = breached ? SlaState.BREACHED : atRisk ? SlaState.AT_RISK : SlaState.ON_TRACK;

        Instant next = Arrays.stream(SlaClock.values())
                .filter(ticket::isRunning)
                .filter(clock -> !has(raised, clock, AlertLevel.BREACHED))
                .map(clock -> has(raised, clock, AlertLevel.AT_RISK) ? ticket.dueAt(clock) : ticket.atRiskAt(clock))
                .min(Comparator.naturalOrder())
                .orElse(null);

        ticket.updateSla(state, next);
    }

    private static boolean has(List<SlaAlert> raised, SlaClock clock, AlertLevel level) {
        return raised.stream().anyMatch(a -> a.getClock() == clock && a.getLevel() == level);
    }

    private void raise(Ticket ticket, SlaClock clock, AlertLevel level, Instant now) {
        if (alerts.insertIfAbsent(ticket.getId(), clock.name(), level.name(), now) == 1) {
            events.publishEvent(new AlertView(ticket.getId(), ticket.getSubject(), clock, level, now));
        }
    }
}
