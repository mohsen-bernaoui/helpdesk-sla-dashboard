package io.github.mohsenbernaoui.helpdesk.ticket;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class TicketComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long ticketId;
    private String author;
    private String body;
    private boolean internal;
    private boolean fromCustomer;
    private Instant createdAt;

    protected TicketComment() {
    }

    public TicketComment(Long ticketId, String author, String body, boolean internal, Instant createdAt) {
        this.ticketId = ticketId;
        this.author = author;
        this.body = body;
        this.internal = internal;
        this.createdAt = createdAt;
    }

    public static TicketComment fromCustomer(Long ticketId, String author, String body, Instant createdAt) {
        var comment = new TicketComment(ticketId, author, body, false, createdAt);
        comment.fromCustomer = true;
        return comment;
    }

    public Long getId() { return id; }
    public String getAuthor() { return author; }
    public String getBody() { return body; }
    public boolean isInternal() { return internal; }
    public boolean isFromCustomer() { return fromCustomer; }
    public Instant getCreatedAt() { return createdAt; }
}
