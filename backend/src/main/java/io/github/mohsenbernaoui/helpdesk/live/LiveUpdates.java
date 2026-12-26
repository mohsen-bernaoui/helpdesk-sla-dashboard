package io.github.mohsenbernaoui.helpdesk.live;

import io.github.mohsenbernaoui.helpdesk.sla.AlertView;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Runs after commit only: browsers never hear about a change that was rolled back. */
@Component
public class LiveUpdates {

    public static final String TICKETS = "/topic/tickets";
    public static final String ALERTS = "/topic/alerts";

    private final QueueCache cache;
    private final SimpMessagingTemplate messaging;

    public LiveUpdates(QueueCache cache, SimpMessagingTemplate messaging) {
        this.cache = cache;
        this.messaging = messaging;
    }

    @TransactionalEventListener
    public void on(TicketChanged change) {
        cache.invalidate();
        messaging.convertAndSend(TICKETS, change);
    }

    @TransactionalEventListener
    public void on(AlertView alert) {
        cache.invalidate();
        messaging.convertAndSend(ALERTS, alert);
    }
}
