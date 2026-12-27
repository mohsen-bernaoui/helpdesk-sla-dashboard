package io.github.mohsenbernaoui.helpdesk.ticket;

import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import io.github.mohsenbernaoui.helpdesk.rating.Ratings;
import java.time.Instant;
import java.util.List;

public final class TicketViews {

    private TicketViews() {
    }

    /** Timestamps only: the browser works out the time left, so a cached row never shows a stale countdown. */
    public record Summary(Long id, long version, String subject, String customerName, Priority priority,
            TicketStatus status, SlaState slaState, String category, Long teamId, String team, Long assigneeId,
            String assignee, Instant createdAt, Instant firstResponseDueAt, Instant firstRespondedAt,
            Instant resolutionDueAt, Instant pausedAt, Instant resolvedAt) {

        static Summary of(Ticket t) {
            var assignee = t.getAssignee();
            return new Summary(t.getId(), t.getVersion(), t.getSubject(), t.getCustomerName(), t.getPriority(),
                    t.getStatus(), t.getSlaState(), t.getCategory().getName(), t.getTeam().getId(),
                    t.getTeam().getName(), assignee == null ? null : assignee.getId(),
                    assignee == null ? null : assignee.getDisplayName(), t.getCreatedAt(),
                    t.getFirstResponseDueAt(), t.getFirstRespondedAt(), t.getResolutionDueAt(), t.getPausedAt(),
                    t.getResolvedAt());
        }
    }

    public record Comment(Long id, String author, String body, boolean internal, boolean fromCustomer, Instant createdAt) {
    }

    public record Event(Long id, String actor, String detail, Instant createdAt) {
    }

    public record Detail(Summary ticket, String description, String customerEmail, String customerToken,
            List<TicketStatus> allowedStatuses,
            List<Comment> comments, List<Event> history, Ratings.Rating rating) {
    }

    public record Queue(List<Summary> items, int page, int size, long total) {
    }

    public record CategoryOption(Long id, String name, String team) {
    }
}
