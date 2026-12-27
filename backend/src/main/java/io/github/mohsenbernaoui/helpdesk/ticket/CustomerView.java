package io.github.mohsenbernaoui.helpdesk.ticket;

import java.time.Instant;
import java.util.List;

/** A ticket as its customer sees it. */
public record CustomerView(String subject, String customerName, TicketStatus status, Instant createdAt,
        List<Message> messages, boolean canReply, String ratingToken) {

    public record Message(boolean fromCustomer, String author, String body, Instant createdAt) {
    }
}
