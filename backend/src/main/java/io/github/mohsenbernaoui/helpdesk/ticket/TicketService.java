package io.github.mohsenbernaoui.helpdesk.ticket;

import io.github.mohsenbernaoui.helpdesk.live.QueueCache;
import io.github.mohsenbernaoui.helpdesk.live.TicketChanged;
import io.github.mohsenbernaoui.helpdesk.rating.Ratings;
import io.github.mohsenbernaoui.helpdesk.sla.SlaMonitor;
import io.github.mohsenbernaoui.helpdesk.sla.SlaPolicyRepository;
import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import io.github.mohsenbernaoui.helpdesk.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {

    private static final int MAX_UNANSWERED = 10;

    public enum StatusFilter {
        ACTIVE, ALL, OPEN, IN_PROGRESS, WAITING_ON_CUSTOMER, RESOLVED, CLOSED;

        List<TicketStatus> statuses() {
            return switch (this) {
                case ACTIVE -> TicketStatus.ACTIVE;
                case ALL -> List.of(TicketStatus.values());
                default -> List.of(TicketStatus.valueOf(name()));
            };
        }
    }

    public record QueueQuery(StatusFilter status, Priority priority, SlaState sla, Long assigneeId, int page, int size) {
    }

    public record NewTicket(String subject, String description, String customerName, String customerEmail,
            Priority priority, Long categoryId) {
    }

    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final TicketHistoryRepository history;
    private final CategoryRepository categories;
    private final SlaPolicyRepository policies;
    private final UserRepository users;
    private final RoutingService routing;
    private final SlaMonitor sla;
    private final QueueCache cache;
    private final Ratings ratings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public TicketService(TicketRepository tickets, TicketCommentRepository comments, TicketHistoryRepository history,
            CategoryRepository categories, SlaPolicyRepository policies, UserRepository users, RoutingService routing,
            SlaMonitor sla, QueueCache cache, Ratings ratings, ApplicationEventPublisher events, Clock clock) {
        this.tickets = tickets;
        this.comments = comments;
        this.history = history;
        this.categories = categories;
        this.policies = policies;
        this.users = users;
        this.routing = routing;
        this.sla = sla;
        this.cache = cache;
        this.ratings = ratings;
        this.events = events;
        this.clock = clock;
    }

    public TicketViews.Queue queue(QueueQuery query) {
        return cache.get(query.toString(), TicketViews.Queue.class, () -> load(query));
    }

    private TicketViews.Queue load(QueueQuery query) {
        Specification<Ticket> spec = (ticket, criteria, cb) -> {
            var where = new ArrayList<Predicate>();
            where.add(ticket.get("status").in(query.status().statuses()));
            if (query.priority() != null) {
                where.add(cb.equal(ticket.get("priority"), query.priority()));
            }
            if (query.sla() != null) {
                where.add(cb.equal(ticket.get("slaState"), query.sla()));
            }
            if (query.assigneeId() != null) {
                where.add(cb.equal(ticket.get("assignee").get("id"), query.assigneeId()));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        // Work in progress is ordered by nearest deadline; history by newest first.
        boolean finished = query.status().statuses().stream().anyMatch(TicketStatus::isDone);
        Sort sort = finished
                ? Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
                // Paused tickets have no running deadline and sort last.
                : Sort.by("nextDueAt", "id");
        var page = tickets.findAll(spec, PageRequest.of(query.page(), query.size(), sort));
        return new TicketViews.Queue(page.map(TicketViews.Summary::of).getContent(), query.page(), query.size(),
                page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public TicketViews.Detail get(Long id) {
        return detail(tickets.findById(id).orElseThrow(TicketService::noSuchTicket));
    }

    @Transactional
    public TicketViews.Detail create(NewTicket request, String actor) {
        var category = categories.findById(request.categoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category."));
        var policy = policies.findById(request.priority()).orElseThrow();
        Instant now = clock.instant();
        var ticket = Ticket.open(request.subject(), request.description(), request.customerName(),
                request.customerEmail(), request.priority(), category, policy, now);
        var agent = routing.assign(ticket, now);
        tickets.saveAndFlush(ticket);
        log(ticket, actor, "Created the ticket", now);
        agent.ifPresent(a -> log(ticket, "Routing", "Assigned to " + a.getDisplayName(), now));
        return saved(ticket, now);
    }

    @Transactional
    public TicketViews.Detail changeStatus(Long id, TicketStatus to, long version, String actor) {
        var ticket = lockAtVersion(id, version);
        Instant now = clock.instant();
        sla.recordBreaches(ticket, now);
        var from = ticket.getStatus();
        ticket.changeStatus(to, now);
        log(ticket, actor, "Changed status from " + from.label() + " to " + to.label(), now);
        if (to == TicketStatus.RESOLVED) {
            ratings.invite(ticket.getId());
        }
        return saved(ticket, now);
    }

    @Transactional
    public TicketViews.Detail comment(Long id, String body, boolean internal, String actor) {
        // Adding to the conversation is safe on an old copy, so no version check here.
        var ticket = tickets.lockById(id).orElseThrow(TicketService::noSuchTicket);
        Instant now = clock.instant();
        sla.recordBreaches(ticket, now);
        ticket.recordReply(internal, now);
        comments.save(new TicketComment(id, actor, body, internal, now));
        return saved(ticket, now);
    }

    @Transactional
    public TicketViews.Detail assign(Long id, Long assigneeId, long version, String actor) {
        var ticket = lockAtVersion(id, version);
        if (ticket.getStatus().isDone()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reopen the ticket before reassigning it.");
        }
        Instant now = clock.instant();
        var agent = assigneeId == null ? null : users.findById(assigneeId)
                .filter(u -> u.getTeam() != null && Objects.equals(u.getTeam().getId(), ticket.getTeam().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Choose someone from the ticket's team."));
        ticket.assignTo(agent, now);
        log(ticket, actor, agent == null ? "Removed the assignee" : "Assigned to " + agent.getDisplayName(), now);
        return saved(ticket, now);
    }

    @Transactional(readOnly = true)
    public CustomerView forCustomer(String token) {
        return view(tickets.findById(ticketId(token)).orElseThrow(TicketService::badLink));
    }

    /** The customer's answer puts a waiting or resolved ticket back in the team's hands. */
    @Transactional
    public CustomerView customerReply(String token, String body) {
        var ticket = tickets.lockById(ticketId(token)).orElseThrow(TicketService::badLink);
        Instant now = clock.instant();
        sla.recordBreaches(ticket, now);
        ticket.customerReplied(now);
        if (unanswered(ticket.getId()) >= MAX_UNANSWERED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "We have your messages. Please wait for our team to answer.");
        }
        comments.save(TicketComment.fromCustomer(ticket.getId(), ticket.getCustomerName(), body, now));
        var from = ticket.getStatus();
        if (from == TicketStatus.WAITING_ON_CUSTOMER || from == TicketStatus.RESOLVED) {
            ticket.changeStatus(TicketStatus.IN_PROGRESS, now);
            log(ticket, ticket.getCustomerName(),
                    "Replied, which moved it from " + from.label() + " to " + ticket.getStatus().label(), now);
        }
        saved(ticket, now);
        return view(ticket);
    }

    private long ticketId(String token) {
        return tickets.idByCustomerToken(token).orElseThrow(TicketService::badLink);
    }

    /** Customer messages since the team last answered. */
    private long unanswered(Long ticketId) {
        long count = 0;
        for (var comment : comments.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)) {
            if (!comment.isInternal()) {
                count = comment.isFromCustomer() ? count + 1 : 0;
            }
        }
        return count;
    }

    /** Only what the customer may see: no internal notes, no staff names, no history. */
    private CustomerView view(Ticket ticket) {
        var messages = comments.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()).stream()
                .filter(c -> !c.isInternal())
                .map(c -> new CustomerView.Message(c.isFromCustomer(),
                        c.isFromCustomer() ? c.getAuthor() : "Support team", c.getBody(), c.getCreatedAt()))
                .toList();
        String rating = !ticket.getStatus().isDone() ? null : ratings.of(ticket.getId())
                .filter(r -> r.score() == null).map(Ratings.Rating::token).orElse(null);
        return new CustomerView(ticket.getSubject(), ticket.getCustomerName(), ticket.getStatus(),
                ticket.getCreatedAt(), messages, ticket.getStatus() != TicketStatus.CLOSED, rating);
    }

    private static ResponseStatusException badLink() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "This ticket link is not valid.");
    }

    private Ticket lockAtVersion(Long id, long version) {
        var ticket = tickets.lockById(id).orElseThrow(TicketService::noSuchTicket);
        if (ticket.getVersion() != version) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Someone else changed this ticket. Reload to see the latest version.");
        }
        return ticket;
    }

    private TicketViews.Detail saved(Ticket ticket, Instant now) {
        sla.refresh(ticket, now);
        // Flush so the response carries the new version.
        tickets.flush();
        events.publishEvent(new TicketChanged(ticket.getId()));
        return detail(ticket);
    }

    private void log(Ticket ticket, String actor, String what, Instant now) {
        history.save(new TicketHistory(ticket.getId(), actor, what, now));
    }

    private TicketViews.Detail detail(Ticket ticket) {
        return new TicketViews.Detail(TicketViews.Summary.of(ticket), ticket.getDescription(),
                ticket.getCustomerEmail(), ticket.getCustomerToken(), ticket.getStatus().next(),
                comments.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()).stream()
                        .map(c -> new TicketViews.Comment(c.getId(), c.getAuthor(), c.getBody(), c.isInternal(), c.isFromCustomer(),
                                c.getCreatedAt()))
                        .toList(),
                history.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId()).stream()
                        .map(h -> new TicketViews.Event(h.getId(), h.getActor(), h.getDetail(), h.getCreatedAt()))
                        .toList(),
                ratings.of(ticket.getId()).orElse(null));
    }

    private static ResponseStatusException noSuchTicket() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "That ticket does not exist.");
    }
}
