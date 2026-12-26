package io.github.mohsenbernaoui.helpdesk.ticket;

import static io.github.mohsenbernaoui.helpdesk.Fixtures.minutes;
import static io.github.mohsenbernaoui.helpdesk.Fixtures.ticket;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import io.github.mohsenbernaoui.helpdesk.user.Role;
import io.github.mohsenbernaoui.helpdesk.user.UserAccount;
import io.github.mohsenbernaoui.helpdesk.user.UserRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RoutingServiceTest {

    @Mock
    TeamRepository teams;
    @Mock
    UserRepository users;
    @Mock
    TicketRepository tickets;
    @InjectMocks
    RoutingService routing;

    @Test
    void choosesTheAgentWithTheFewestActiveTickets() {
        var busy = agent(1, null);
        var free = agent(2, minutes(5));
        available(busy, free);
        load(load(1, 3), load(2, 1));
        var ticket = ticket();

        assertThat(routing.assign(ticket, minutes(10))).contains(free);
        assertThat(ticket.getAssignee()).isSameAs(free);
        assertThat(free.getLastAssignedAt()).isEqualTo(minutes(10));
    }

    @Test
    void breaksATieWithWhoeverWasAssignedLongestAgo() {
        var recent = agent(1, minutes(9));
        var older = agent(2, minutes(2));
        available(recent, older);
        load();

        assertThat(routing.assign(ticket(), minutes(10))).contains(older);
    }

    @Test
    void prefersAnAgentWhoWasNeverAssigned() {
        var assignedBefore = agent(1, minutes(1));
        var newcomer = agent(2, null);
        available(assignedBefore, newcomer);
        load();

        assertThat(routing.assign(ticket(), minutes(10))).contains(newcomer);
    }

    @Test
    void leavesTheTicketUnassignedWhenNobodyIsAvailable() {
        available();
        var ticket = ticket();

        assertThat(routing.assign(ticket, minutes(10))).isEmpty();
        assertThat(ticket.getAssignee()).isNull();
    }

    @Test
    void locksTheTeamBeforeReadingWorkload() {
        available();

        routing.assign(ticket(), minutes(10));

        var order = inOrder(teams, users);
        order.verify(teams).lock(1L);
        order.verify(users).findByTeamIdAndRoleAndAvailableTrue(1L, Role.AGENT);
    }

    private void available(UserAccount... agents) {
        when(users.findByTeamIdAndRoleAndAvailableTrue(1L, Role.AGENT)).thenReturn(Arrays.asList(agents));
    }

    private void load(TicketRepository.Load... loads) {
        when(tickets.countByAssignee(any(), any())).thenReturn(List.of(loads));
    }

    private static UserAccount agent(long id, Instant lastAssigned) {
        var agent = new UserAccount("a" + id, "Agent " + id, "x", Role.AGENT, new Team(1L, "Technical"));
        ReflectionTestUtils.setField(agent, "id", id);
        ReflectionTestUtils.setField(agent, "lastAssignedAt", lastAssigned);
        return agent;
    }

    private static TicketRepository.Load load(long agent, long count) {
        return new TicketRepository.Load() {
            @Override
            public Long getAgentId() {
                return agent;
            }

            @Override
            public long getTickets() {
                return count;
            }
        };
    }
}
