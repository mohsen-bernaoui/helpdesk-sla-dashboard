package io.github.mohsenbernaoui.helpdesk.ticket;

import java.util.List;

public enum TicketStatus {
    OPEN("Open"),
    IN_PROGRESS("In progress"),
    WAITING_ON_CUSTOMER("Waiting on customer"),
    RESOLVED("Resolved"),
    CLOSED("Closed");

    public static final List<TicketStatus> ACTIVE = List.of(OPEN, IN_PROGRESS, WAITING_ON_CUSTOMER);

    private final String label;

    TicketStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** The only moves a ticket may make from this status. */
    public List<TicketStatus> next() {
        return switch (this) {
            case OPEN -> List.of(IN_PROGRESS);
            case IN_PROGRESS -> List.of(WAITING_ON_CUSTOMER, RESOLVED);
            case WAITING_ON_CUSTOMER -> List.of(IN_PROGRESS, RESOLVED);
            case RESOLVED -> List.of(IN_PROGRESS, CLOSED);
            case CLOSED -> List.of();
        };
    }

    public boolean isDone() {
        return this == RESOLVED || this == CLOSED;
    }
}
