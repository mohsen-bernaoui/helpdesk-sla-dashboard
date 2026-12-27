package io.github.mohsenbernaoui.helpdesk.ticket;

import io.github.mohsenbernaoui.helpdesk.LinkToken;
import io.github.mohsenbernaoui.helpdesk.sla.SlaClock;
import io.github.mohsenbernaoui.helpdesk.sla.SlaPolicy;
import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import io.github.mohsenbernaoui.helpdesk.user.UserAccount;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import org.hibernate.annotations.OptimisticLock;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Entity
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version
    private long version;
    private String subject;
    private String description;
    private String customerName;
    private String customerEmail;
    private String customerToken;
    @Enumerated(EnumType.STRING)
    private Priority priority;
    @Enumerated(EnumType.STRING)
    private TicketStatus status;
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
    @ManyToOne(fetch = FetchType.LAZY)
    private Team team;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserAccount assignee;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant firstResponseDueAt;
    private Instant firstResponseAtRiskAt;
    private Instant firstRespondedAt;
    private Instant resolutionDueAt;
    private Instant resolutionAtRiskAt;
    private Instant pausedAt;
    private Instant resolvedAt;

    // Bookkeeping written by the SLA monitor. It does not bump the version,
    // so a background scan never makes an agent's edit look stale.
    @OptimisticLock(excluded = true)
    private Instant nextAlertAt;
    /** The earliest deadline still running; what the queue is ordered by. */
    @OptimisticLock(excluded = true)
    private Instant nextDueAt;
    @OptimisticLock(excluded = true)
    @Enumerated(EnumType.STRING)
    private SlaState slaState = SlaState.ON_TRACK;

    protected Ticket() {
    }

    public static Ticket open(String subject, String description, String customerName, String customerEmail,
            Priority priority, Category category, SlaPolicy policy, Instant now) {
        var ticket = new Ticket();
        ticket.subject = subject;
        ticket.description = description;
        ticket.customerName = customerName;
        ticket.customerEmail = customerEmail;
        ticket.customerToken = LinkToken.random();
        ticket.priority = priority;
        ticket.category = category;
        ticket.team = category.getTeam();
        ticket.status = TicketStatus.OPEN;
        ticket.createdAt = now;
        ticket.updatedAt = now;
        var firstResponse = Duration.ofMinutes(policy.getFirstResponseMinutes());
        var resolution = Duration.ofMinutes(policy.getResolutionMinutes());
        ticket.firstResponseDueAt = now.plus(firstResponse);
        ticket.firstResponseAtRiskAt = now.plus(atRiskAfter(firstResponse));
        ticket.resolutionDueAt = now.plus(resolution);
        ticket.resolutionAtRiskAt = now.plus(atRiskAfter(resolution));
        ticket.nextAlertAt = ticket.firstResponseAtRiskAt;
        ticket.nextDueAt = ticket.firstResponseDueAt;
        return ticket;
    }

    /** A running clock is at risk once a quarter of its time is left. */
    private static Duration atRiskAfter(Duration allowed) {
        return allowed.multipliedBy(3).dividedBy(4);
    }

    public void changeStatus(TicketStatus to, Instant now) {
        if (!status.next().contains(to)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A ticket that is " + status.label().toLowerCase() + " cannot become "
                            + to.label().toLowerCase() + ".");
        }
        if (status == TicketStatus.WAITING_ON_CUSTOMER) {
            // Push both resolution instants back by the pause. An overdue ticket stays overdue by the same amount.
            var paused = Duration.between(pausedAt, now);
            resolutionDueAt = resolutionDueAt.plus(paused);
            resolutionAtRiskAt = resolutionAtRiskAt.plus(paused);
            pausedAt = null;
        }
        if (to == TicketStatus.WAITING_ON_CUSTOMER) {
            pausedAt = now;
        } else if (to == TicketStatus.RESOLVED) {
            resolvedAt = now;
            if (firstRespondedAt == null) {
                firstRespondedAt = now;
            }
        } else if (to == TicketStatus.IN_PROGRESS) {
            resolvedAt = null;
        }
        status = to;
        updatedAt = now;
    }

    public void recordReply(boolean internalNote, Instant now) {
        if (status == TicketStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A closed ticket cannot be changed.");
        }
        if (!internalNote && firstRespondedAt == null) {
            firstRespondedAt = now;
        }
        updatedAt = now;
    }

    /** A message from the customer. It is not a first response: only the team can give one. */
    public void customerReplied(Instant now) {
        if (status == TicketStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This ticket is closed.");
        }
        updatedAt = now;
    }

    public void assignTo(UserAccount agent, Instant now) {
        assignee = agent;
        updatedAt = now;
    }

    public boolean isRunning(SlaClock clock) {
        if (status.isDone()) {
            return false;
        }
        return switch (clock) {
            case FIRST_RESPONSE -> firstRespondedAt == null;
            case RESOLUTION -> status != TicketStatus.WAITING_ON_CUSTOMER;
        };
    }

    public Instant dueAt(SlaClock clock) {
        return clock == SlaClock.FIRST_RESPONSE ? firstResponseDueAt : resolutionDueAt;
    }

    public Instant atRiskAt(SlaClock clock) {
        return clock == SlaClock.FIRST_RESPONSE ? firstResponseAtRiskAt : resolutionAtRiskAt;
    }

    public void updateSla(SlaState state, Instant nextAlert) {
        slaState = state;
        nextAlertAt = nextAlert;
        nextDueAt = Arrays.stream(SlaClock.values())
                .filter(this::isRunning)
                .map(this::dueAt)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    public Long getId() { return id; }
    public long getVersion() { return version; }
    public String getSubject() { return subject; }
    public String getDescription() { return description; }
    public String getCustomerName() { return customerName; }
    public String getCustomerEmail() { return customerEmail; }
    public String getCustomerToken() { return customerToken; }
    public Priority getPriority() { return priority; }
    public TicketStatus getStatus() { return status; }
    public Category getCategory() { return category; }
    public Team getTeam() { return team; }
    public UserAccount getAssignee() { return assignee; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getFirstResponseDueAt() { return firstResponseDueAt; }
    public Instant getFirstRespondedAt() { return firstRespondedAt; }
    public Instant getResolutionDueAt() { return resolutionDueAt; }
    public Instant getPausedAt() { return pausedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getNextAlertAt() { return nextAlertAt; }
    public SlaState getSlaState() { return slaState; }
}
