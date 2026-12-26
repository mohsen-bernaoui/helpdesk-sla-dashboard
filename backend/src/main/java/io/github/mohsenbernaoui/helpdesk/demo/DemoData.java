package io.github.mohsenbernaoui.helpdesk.demo;

import io.github.mohsenbernaoui.helpdesk.sla.SlaClock;
import io.github.mohsenbernaoui.helpdesk.sla.SlaMonitor;
import io.github.mohsenbernaoui.helpdesk.sla.SlaPolicyRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.CategoryRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import io.github.mohsenbernaoui.helpdesk.ticket.RoutingService;
import io.github.mohsenbernaoui.helpdesk.ticket.TeamRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.Ticket;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketComment;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketCommentRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketHistory;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketHistoryRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketStatus;
import io.github.mohsenbernaoui.helpdesk.user.Role;
import io.github.mohsenbernaoui.helpdesk.user.UserAccount;
import io.github.mohsenbernaoui.helpdesk.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import io.github.mohsenbernaoui.helpdesk.rating.Ratings;
import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Sample users and tickets for trying the app locally. Only active with the "demo" profile. */
@Component
@Profile("demo")
class DemoData implements ApplicationRunner {

    static final String PASSWORD = "demo1234";

    private final UserRepository users;
    private final TeamRepository teams;
    private final CategoryRepository categories;
    private final SlaPolicyRepository policies;
    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final TicketHistoryRepository history;
    private final RoutingService routing;
    private final SlaMonitor sla;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final Ratings ratings;

    DemoData(UserRepository users, TeamRepository teams, CategoryRepository categories, SlaPolicyRepository policies,
            TicketRepository tickets, TicketCommentRepository comments, TicketHistoryRepository history,
            RoutingService routing, SlaMonitor sla, PasswordEncoder passwords, Ratings ratings, Clock clock) {
        this.users = users;
        this.teams = teams;
        this.categories = categories;
        this.policies = policies;
        this.tickets = tickets;
        this.comments = comments;
        this.history = history;
        this.routing = routing;
        this.sla = sla;
        this.passwords = passwords;
        this.clock = clock;
        this.ratings = ratings;
    }

    /** replyAfter and resolveAfter are minutes from opening, or null if it has not happened. */
    private record Seed(String subject, String category, Priority priority, String customer, int minutesAgo,
            Integer replyAfter, Integer waitAfter, Integer resolveAfter) {
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        user("sam", "Sam Rivera", Role.SUPERVISOR, null);
        user("amy", "Amy Chen", Role.AGENT, "Technical");
        user("omar", "Omar Haddad", Role.AGENT, "Technical");
        user("lina", "Lina Rossi", Role.AGENT, "Billing");
        user("noah", "Noah Becker", Role.AGENT, "Accounts");

        var seeds = new Seed[] {
            new Seed("Checkout page returns an error", "Service outage", Priority.URGENT, "Marta Silva", 22, null, null, null),
            new Seed("Cannot sign in after password reset", "Login problem", Priority.HIGH, "Kenji Ito", 50, null, null, null),
            new Seed("Export to CSV drops the last row", "Bug report", Priority.MEDIUM, "Ravi Patel", 1180, 90, null, null),
            new Seed("Charged twice for March", "Invoice question", Priority.HIGH, "Elena Popova", 430, 35, null, null),
            new Seed("Dashboard loads slowly on Monday mornings", "Bug report", Priority.LOW, "Tom Becker", 300, 120, null, null),
            new Seed("Refund for cancelled seats", "Refund request", Priority.MEDIUM, "Chidi Okafor", 200, 45, 60, null),
            new Seed("Change the account owner", "Account change", Priority.LOW, "Sofia Marin", 90, null, null, null),
            new Seed("API returns 500 for large uploads", "Bug report", Priority.URGENT, "Lukas Weber", 195, 9, null, null),
            new Seed("Invoice shows the old company address", "Invoice question", Priority.LOW, "Aisha Khan", 40, null, null, null),
            new Seed("Two-factor code never arrives", "Login problem", Priority.MEDIUM, "Diego Torres", 30, null, null, null),
            new Seed("Webhook deliveries stopped overnight", "Service outage", Priority.HIGH, "Nadia Haddad", 20, null, null, null),
            new Seed("VAT number missing on receipts", "Invoice question", Priority.MEDIUM, "Pierre Laurent", 2900, 100, null, 700),
            new Seed("Search ignores accented letters", "Bug report", Priority.LOW, "Ines Costa", 3100, 200, null, 1500),
            new Seed("Remove a former employee's access", "Account change", Priority.HIGH, "Grace Kim", 1500, 20, null, 260),
            new Seed("Refund not received after 10 days", "Refund request", Priority.HIGH, "Omar Farouk", 4300, 150, null, 900),
        };

        var categoryByName = categories.findAll().stream()
                .collect(Collectors.toMap(c -> c.getName(), c -> c));
        Instant now = clock.instant();
        for (Seed seed : Stream.concat(history(seeds), Stream.of(seeds)).toList()) {
            Instant opened = now.minus(Duration.ofMinutes(seed.minutesAgo()));
            var ticket = Ticket.open(seed.subject(), "Reported by the customer: " + seed.subject() + ".",
                    seed.customer(), seed.customer().toLowerCase().replaceAll("[^a-z]+", ".") + "@example.com",
                    seed.priority(), categoryByName.get(seed.category()),
                    policies.findById(seed.priority()).orElseThrow(), opened);
            var agent = routing.assign(ticket, opened);
            tickets.saveAndFlush(ticket);
            history.save(new TicketHistory(ticket.getId(), "Demo data", "Created the ticket", opened));
            agent.ifPresent(a -> history.save(new TicketHistory(ticket.getId(), "Routing",
                    "Assigned to " + a.getDisplayName(), opened)));
            replay(ticket, seed, opened, agent.map(UserAccount::getDisplayName).orElse("Support"));
            // Look at each moment a scan would have acted on, so demo alerts carry believable times.
            Stream.of(SlaClock.values())
                    .filter(ticket::isRunning)
                    .flatMap(c -> Stream.of(ticket.atRiskAt(c), ticket.dueAt(c).plusMillis(1)))
                    .filter(moment -> moment.isBefore(now))
                    .sorted()
                    .forEach(moment -> sla.refresh(ticket, moment));
            sla.refresh(ticket, now);
            if (seed.resolveAfter() != null) {
                tickets.flush();
                rate(ticket, opened.plus(Duration.ofMinutes(seed.resolveAfter())), now);
            }
        }
    }

    /** A month of finished work, so the trend chart has something to show. Fixed seed: every start looks alike. */
    private static Stream<Seed> history(Seed[] current) {
        var random = new Random(7);
        var out = new ArrayList<Seed>();
        for (int day = 29; day >= 3; day--) {
            for (int n = 1 + random.nextInt(3); n > 0; n--) {
                var like = current[random.nextInt(current.length)];
                // Mostly well inside the targets, sometimes far outside them.
                int resolve = random.nextInt(6) == 0
                        ? allowed(like.priority()) + 30 + random.nextInt(300)
                        : 20 + random.nextInt(allowed(like.priority()) / 2);
                int reply = Math.min(resolve - 1, 3 + random.nextInt(10));
                out.add(new Seed(like.subject(), like.category(), like.priority(), like.customer(),
                        day * 1440 + random.nextInt(600), reply, null, resolve));
            }
        }
        return out.stream();
    }

    /** Resolution targets of the default policies, in minutes. */
    private static int allowed(Priority priority) {
        return switch (priority) {
            case URGENT -> 240;
            case HIGH -> 480;
            case MEDIUM -> 1440;
            case LOW -> 2880;
        };
    }

    private void rate(Ticket ticket, Instant resolved, Instant now) {
        ratings.invite(ticket.getId());
        Instant answered = resolved.plus(Duration.ofHours(2));
        // Not every customer answers.
        if (ticket.getId() % 3 == 0 || answered.isAfter(now)) {
            return;
        }
        int score = (ticket.getSlaState() == SlaState.BREACHED ? 2 : 4) + (int) (ticket.getId() % 2);
        ratings.record(ratings.of(ticket.getId()).orElseThrow().token(), score, null, answered);
    }

    private void replay(Ticket ticket, Seed seed, Instant opened, String agent) {
        if (seed.replyAfter() == null) {
            return;
        }
        Instant replied = opened.plus(Duration.ofMinutes(seed.replyAfter()));
        ticket.changeStatus(TicketStatus.IN_PROGRESS, replied);
        sla.recordBreaches(ticket, replied);
        ticket.recordReply(false, replied);
        comments.save(new TicketComment(ticket.getId(), agent,
                "Thanks for the report. I am looking into it and will update you here.", false, replied));
        if (seed.waitAfter() != null) {
            ticket.changeStatus(TicketStatus.WAITING_ON_CUSTOMER, opened.plus(Duration.ofMinutes(seed.waitAfter())));
        }
        if (seed.resolveAfter() != null) {
            Instant resolved = opened.plus(Duration.ofMinutes(seed.resolveAfter()));
            sla.recordBreaches(ticket, resolved);
            ticket.changeStatus(TicketStatus.RESOLVED, resolved);
        }
    }

    private void user(String username, String name, Role role, String team) {
        users.save(new UserAccount(username, name, passwords.encode(PASSWORD), role,
                team == null ? null : teams.findByName(team).orElseThrow()));
    }
}
