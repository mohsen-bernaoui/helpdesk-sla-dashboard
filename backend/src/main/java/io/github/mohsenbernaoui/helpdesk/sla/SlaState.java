package io.github.mohsenbernaoui.helpdesk.sla;

/** The worst thing currently true about a ticket's clocks. A breach stays with the ticket. */
public enum SlaState {
    ON_TRACK, AT_RISK, BREACHED
}
