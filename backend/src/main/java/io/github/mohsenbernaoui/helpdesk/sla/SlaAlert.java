package io.github.mohsenbernaoui.helpdesk.sla;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class SlaAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long ticketId;
    @Enumerated(EnumType.STRING)
    private SlaClock clock;
    @Enumerated(EnumType.STRING)
    private AlertLevel level;
    private Instant raisedAt;

    protected SlaAlert() {
    }

    public SlaAlert(Long ticketId, SlaClock clock, AlertLevel level, Instant raisedAt) {
        this.ticketId = ticketId;
        this.clock = clock;
        this.level = level;
        this.raisedAt = raisedAt;
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public SlaClock getClock() { return clock; }
    public AlertLevel getLevel() { return level; }
    public Instant getRaisedAt() { return raisedAt; }
}
