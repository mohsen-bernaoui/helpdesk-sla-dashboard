package io.github.mohsenbernaoui.helpdesk.sla;

import java.time.Instant;

public record AlertView(Long ticketId, String subject, SlaClock clock, AlertLevel level, Instant raisedAt) {
}
