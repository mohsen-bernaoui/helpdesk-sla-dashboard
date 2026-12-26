package io.github.mohsenbernaoui.helpdesk.ticket;

import io.github.mohsenbernaoui.helpdesk.sla.SlaState;
import io.github.mohsenbernaoui.helpdesk.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TicketController {

    record CreateTicket(
            @NotBlank @Size(max = 160) String subject,
            @NotBlank @Size(max = 5000) String description,
            @NotBlank @Size(max = 100) String customerName,
            @NotBlank @Email @Size(max = 160) String customerEmail,
            @NotNull Priority priority,
            @NotNull Long categoryId) {
    }

    record NewComment(@NotBlank @Size(max = 5000) String body, boolean internal) {
    }

    record StatusChange(@NotNull TicketStatus status, @NotNull Long version) {
    }

    record Assignment(Long assigneeId, @NotNull Long version) {
    }

    private final TicketService tickets;
    private final CategoryRepository categories;
    private final UserRepository users;

    TicketController(TicketService tickets, CategoryRepository categories, UserRepository users) {
        this.tickets = tickets;
        this.categories = categories;
        this.users = users;
    }

    @GetMapping("/api/tickets")
    TicketViews.Queue queue(
            @RequestParam(defaultValue = "ACTIVE") TicketService.StatusFilter status,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) SlaState sla,
            @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt jwt) {
        Long assignee = mine ? users.findByUsername(jwt.getSubject()).orElseThrow().getId() : null;
        return tickets.queue(new TicketService.QueueQuery(status, priority, sla, assignee,
                Math.clamp(page, 0, Integer.MAX_VALUE / 100), Math.clamp(size, 1, 100)));
    }

    @GetMapping("/api/tickets/{id}")
    TicketViews.Detail get(@PathVariable Long id) {
        return tickets.get(id);
    }

    @PostMapping("/api/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    TicketViews.Detail create(@Valid @RequestBody CreateTicket body, @AuthenticationPrincipal Jwt jwt) {
        return tickets.create(new TicketService.NewTicket(body.subject().strip(), body.description().strip(),
                body.customerName().strip(), body.customerEmail().strip(), body.priority(), body.categoryId()),
                name(jwt));
    }

    @PostMapping("/api/tickets/{id}/comments")
    TicketViews.Detail comment(@PathVariable Long id, @Valid @RequestBody NewComment body,
            @AuthenticationPrincipal Jwt jwt) {
        return tickets.comment(id, body.body().strip(), body.internal(), name(jwt));
    }

    @PutMapping("/api/tickets/{id}/status")
    TicketViews.Detail status(@PathVariable Long id, @Valid @RequestBody StatusChange body,
            @AuthenticationPrincipal Jwt jwt) {
        return tickets.changeStatus(id, body.status(), body.version(), name(jwt));
    }

    @PutMapping("/api/tickets/{id}/assignee")
    TicketViews.Detail assignee(@PathVariable Long id, @Valid @RequestBody Assignment body,
            @AuthenticationPrincipal Jwt jwt) {
        return tickets.assign(id, body.assigneeId(), body.version(), name(jwt));
    }

    @GetMapping("/api/categories")
    @Transactional(readOnly = true)
    List<TicketViews.CategoryOption> categories() {
        return categories.findAllByOrderByName().stream()
                .map(c -> new TicketViews.CategoryOption(c.getId(), c.getName(), c.getTeam().getName()))
                .toList();
    }

    private static String name(Jwt jwt) {
        return jwt.getClaimAsString("name");
    }
}
