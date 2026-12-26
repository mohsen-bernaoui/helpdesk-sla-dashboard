package io.github.mohsenbernaoui.helpdesk.ticket;

import static io.github.mohsenbernaoui.helpdesk.Fixtures.minutes;
import static io.github.mohsenbernaoui.helpdesk.Fixtures.ticket;
import static io.github.mohsenbernaoui.helpdesk.sla.SlaClock.FIRST_RESPONSE;
import static io.github.mohsenbernaoui.helpdesk.sla.SlaClock.RESOLUTION;
import static io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus.CLOSED;
import static io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus.IN_PROGRESS;
import static io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus.OPEN;
import static io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus.RESOLVED;
import static io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus.WAITING_ON_CUSTOMER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class TicketTest {

    @Test
    void setsDeadlinesFromThePolicyAndWarnsAtThreeQuarters() {
        var ticket = ticket();

        assertThat(ticket.dueAt(FIRST_RESPONSE)).isEqualTo(minutes(60));
        assertThat(ticket.atRiskAt(FIRST_RESPONSE)).isEqualTo(minutes(45));
        assertThat(ticket.dueAt(RESOLUTION)).isEqualTo(minutes(240));
        assertThat(ticket.atRiskAt(RESOLUTION)).isEqualTo(minutes(180));
    }

    @Test
    void allowsOnlyTheDocumentedMoves() {
        assertThat(OPEN.next()).containsExactly(IN_PROGRESS);
        assertThat(IN_PROGRESS.next()).containsExactly(WAITING_ON_CUSTOMER, RESOLVED);
        assertThat(WAITING_ON_CUSTOMER.next()).containsExactly(IN_PROGRESS, RESOLVED);
        assertThat(RESOLVED.next()).containsExactly(IN_PROGRESS, CLOSED);
        assertThat(CLOSED.next()).isEmpty();
        assertThatThrownBy(() -> ticket().changeStatus(CLOSED, minutes(1)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("open cannot become closed");
    }

    @Test
    void waitingPausesOnlyTheResolutionClock() {
        var ticket = ticket();
        ticket.changeStatus(IN_PROGRESS, minutes(5));
        ticket.changeStatus(WAITING_ON_CUSTOMER, minutes(10));

        assertThat(ticket.isRunning(RESOLUTION)).isFalse();
        assertThat(ticket.isRunning(FIRST_RESPONSE)).isTrue();

        ticket.changeStatus(IN_PROGRESS, minutes(40));

        assertThat(ticket.dueAt(RESOLUTION)).isEqualTo(minutes(270));
        assertThat(ticket.atRiskAt(RESOLUTION)).isEqualTo(minutes(210));
        assertThat(ticket.dueAt(FIRST_RESPONSE)).isEqualTo(minutes(60));
    }

    @Test
    void anOverdueTicketIsStillOverdueByTheSameAmountAfterAPause() {
        var ticket = ticket();
        ticket.changeStatus(IN_PROGRESS, minutes(5));
        ticket.changeStatus(WAITING_ON_CUSTOMER, minutes(250));
        ticket.changeStatus(IN_PROGRESS, minutes(310));

        assertThat(ticket.dueAt(RESOLUTION)).isEqualTo(minutes(300));
    }

    @Test
    void onlyAPublicReplyStopsTheFirstResponseClock() {
        var ticket = ticket();
        ticket.recordReply(true, minutes(5));
        assertThat(ticket.isRunning(FIRST_RESPONSE)).isTrue();

        ticket.recordReply(false, minutes(6));
        assertThat(ticket.isRunning(FIRST_RESPONSE)).isFalse();
        assertThat(ticket.getFirstRespondedAt()).isEqualTo(minutes(6));
    }

    @Test
    void reopeningKeepsTheOriginalDeadline() {
        var ticket = ticket();
        ticket.changeStatus(IN_PROGRESS, minutes(5));
        ticket.changeStatus(RESOLVED, minutes(100));
        assertThat(ticket.getFirstRespondedAt()).isEqualTo(minutes(100));
        assertThat(ticket.isRunning(RESOLUTION)).isFalse();

        ticket.changeStatus(IN_PROGRESS, minutes(500));

        assertThat(ticket.getResolvedAt()).isNull();
        assertThat(ticket.dueAt(RESOLUTION)).isEqualTo(minutes(240));
        assertThat(ticket.isRunning(RESOLUTION)).isTrue();
    }
}
