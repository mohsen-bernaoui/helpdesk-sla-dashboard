package io.github.mohsenbernaoui.helpdesk.ticket;

import io.github.mohsenbernaoui.helpdesk.user.Role;
import io.github.mohsenbernaoui.helpdesk.user.UserAccount;
import io.github.mohsenbernaoui.helpdesk.user.UserRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class RoutingService {

    private final TeamRepository teams;
    private final UserRepository users;
    private final TicketRepository tickets;

    public RoutingService(TeamRepository teams, UserRepository users, TicketRepository tickets) {
        this.teams = teams;
        this.users = users;
        this.tickets = tickets;
    }

    /**
     * Gives the ticket to the available agent in its team with the fewest active tickets; on a tie,
     * the one assigned longest ago. With nobody available the ticket stays unassigned.
     * Must run inside the transaction that saves the ticket.
     */
    public Optional<UserAccount> assign(Ticket ticket, Instant now) {
        Long teamId = ticket.getTeam().getId();
        teams.lock(teamId);
        var candidates = users.findByTeamIdAndRoleAndAvailableTrue(teamId, Role.AGENT);
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        Map<Long, Long> load = tickets
                .countByAssignee(candidates.stream().map(UserAccount::getId).toList(), TicketStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(TicketRepository.Load::getAgentId, TicketRepository.Load::getTickets));
        var agent = candidates.stream().min(
                Comparator.<UserAccount>comparingLong(u -> load.getOrDefault(u.getId(), 0L))
                        .thenComparing(UserAccount::getLastAssignedAt,
                                Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(UserAccount::getId));
        agent.ifPresent(a -> {
            ticket.assignTo(a, now);
            a.assignedAt(now);
        });
        return agent;
    }
}
