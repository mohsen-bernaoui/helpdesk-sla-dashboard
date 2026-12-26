package io.github.mohsenbernaoui.helpdesk.sla;

import static io.github.mohsenbernaoui.helpdesk.Fixtures.minutes;
import static io.github.mohsenbernaoui.helpdesk.Fixtures.ticket;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class SlaMonitorTest {

    private final List<SlaAlert> stored = new ArrayList<>();
    private final List<AlertView> published = new ArrayList<>();
    private SlaMonitor monitor;

    @BeforeEach
    void repositoryThatIgnoresDuplicates() {
        var repository = mock(SlaAlertRepository.class);
        lenient().when(repository.insertIfAbsent(anyLong(), anyString(), anyString(), any())).thenAnswer(call -> {
            var clock = SlaClock.valueOf(call.getArgument(1));
            var level = AlertLevel.valueOf(call.getArgument(2));
            if (stored.stream().anyMatch(a -> a.getClock() == clock && a.getLevel() == level)) {
                return 0;
            }
            stored.add(new SlaAlert(call.getArgument(0), clock, level, call.<Instant>getArgument(3)));
            return 1;
        });
        when(repository.findByTicketId(7L)).thenReturn(stored);
        ApplicationEventPublisher events = event -> published.add((AlertView) event);
        monitor = new SlaMonitor(repository, events);
    }

    @Test
    void staysQuietBeforeTheWarningPoint() {
        var ticket = ticket();

        monitor.refresh(ticket, minutes(45).minusMillis(1));

        assertThat(published).isEmpty();
        assertThat(ticket.getSlaState()).isEqualTo(SlaState.ON_TRACK);
        assertThat(ticket.getNextAlertAt()).isEqualTo(minutes(45));
    }

    @Test
    void warnsExactlyAtThreeQuarters() {
        var ticket = ticket();

        monitor.refresh(ticket, minutes(45));

        assertThat(published).singleElement().satisfies(a -> {
            assertThat(a.clock()).isEqualTo(SlaClock.FIRST_RESPONSE);
            assertThat(a.level()).isEqualTo(AlertLevel.AT_RISK);
        });
        assertThat(ticket.getSlaState()).isEqualTo(SlaState.AT_RISK);
        assertThat(ticket.getNextAlertAt()).isEqualTo(minutes(60));
    }

    @Test
    void theDeadlineItselfIsStillOnTimeAndOneMillisecondLaterIsNot() {
        var ticket = ticket();
        monitor.refresh(ticket, minutes(60));
        assertThat(published).extracting(AlertView::level).containsExactly(AlertLevel.AT_RISK);

        monitor.refresh(ticket, minutes(60).plusMillis(1));

        assertThat(published).extracting(AlertView::level)
                .containsExactly(AlertLevel.AT_RISK, AlertLevel.BREACHED);
        assertThat(ticket.getSlaState()).isEqualTo(SlaState.BREACHED);
        assertThat(ticket.getNextAlertAt()).isEqualTo(minutes(180));
    }

    @Test
    void announcesEachAlertOnce() {
        var ticket = ticket();

        monitor.refresh(ticket, minutes(50));
        monitor.refresh(ticket, minutes(51));

        assertThat(published).hasSize(1);
    }

    @Test
    void skipsTheWarningWhenADeadlineIsAlreadyMissed() {
        var ticket = ticket();

        monitor.refresh(ticket, minutes(600));

        assertThat(published).extracting(AlertView::level)
                .containsExactly(AlertLevel.BREACHED, AlertLevel.BREACHED);
        assertThat(ticket.getNextAlertAt()).isNull();
    }

    @Test
    void aReplyInTimeClearsTheAtRiskState() {
        var ticket = ticket();
        monitor.refresh(ticket, minutes(50));

        monitor.recordBreaches(ticket, minutes(55));
        ticket.recordReply(false, minutes(55));
        monitor.refresh(ticket, minutes(55));

        assertThat(ticket.getSlaState()).isEqualTo(SlaState.ON_TRACK);
        assertThat(ticket.getNextAlertAt()).isEqualTo(minutes(180));
    }

    @Test
    void recordsAMissThatHappenedBetweenTwoScans() {
        var ticket = ticket();
        ticket.changeStatus(TicketStatus.IN_PROGRESS, minutes(1));
        ticket.recordReply(false, minutes(1));

        monitor.recordBreaches(ticket, minutes(241));
        ticket.changeStatus(TicketStatus.RESOLVED, minutes(241));
        monitor.refresh(ticket, minutes(241));

        assertThat(published).singleElement().satisfies(a -> assertThat(a.clock()).isEqualTo(SlaClock.RESOLUTION));
        assertThat(ticket.getSlaState()).isEqualTo(SlaState.BREACHED);
        assertThat(ticket.getNextAlertAt()).isNull();
    }

    @Test
    void doesNotBreachWhilePaused() {
        var ticket = ticket();
        ticket.changeStatus(TicketStatus.IN_PROGRESS, minutes(1));
        ticket.recordReply(false, minutes(1));
        ticket.changeStatus(TicketStatus.WAITING_ON_CUSTOMER, minutes(2));

        monitor.refresh(ticket, minutes(10_000));

        assertThat(published).isEmpty();
        assertThat(ticket.getNextAlertAt()).isNull();
    }
}
