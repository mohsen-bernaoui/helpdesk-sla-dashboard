package io.github.mohsenbernaoui.helpdesk.ticket;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Open without signing in: holding the ticket's private link is the permission. */
@RestController
@RequestMapping("/api/public/tickets/{token}")
class CustomerController {

    record Reply(@NotBlank @Size(max = 5000) String body) {
    }

    private final TicketService tickets;

    CustomerController(TicketService tickets) {
        this.tickets = tickets;
    }

    @GetMapping
    CustomerView ticket(@PathVariable String token) {
        return tickets.forCustomer(token);
    }

    @PostMapping("/replies")
    CustomerView reply(@PathVariable String token, @Valid @RequestBody Reply reply) {
        return tickets.customerReply(token, reply.body().strip());
    }
}
