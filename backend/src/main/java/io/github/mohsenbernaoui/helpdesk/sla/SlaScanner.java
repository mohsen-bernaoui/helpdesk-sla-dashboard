package io.github.mohsenbernaoui.helpdesk.sla;

import io.github.mohsenbernaoui.helpdesk.ticket.TicketRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SlaScanner {

    private static final Logger log = LoggerFactory.getLogger(SlaScanner.class);

    private final TicketRepository tickets;
    private final SlaMonitor monitor;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public SlaScanner(TicketRepository tickets, SlaMonitor monitor, TransactionTemplate transaction, Clock clock) {
        this.tickets = tickets;
        this.monitor = monitor;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${helpdesk.sla.scan-interval}")
    public void scan() {
        Instant now = clock.instant();
        for (Long id : tickets.findIdsWithAlertDue(now)) {
            // One transaction per ticket: a failure on one does not hold back the rest.
            try {
                transaction.executeWithoutResult(status ->
                        tickets.lockIfAlertDue(id, now).ifPresent(ticket -> monitor.refresh(ticket, now)));
            } catch (RuntimeException e) {
                log.error("SLA check failed for ticket {}", id, e);
            }
        }
    }
}
