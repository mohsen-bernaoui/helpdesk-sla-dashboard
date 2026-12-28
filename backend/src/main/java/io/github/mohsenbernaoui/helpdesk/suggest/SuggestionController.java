package io.github.mohsenbernaoui.helpdesk.suggest;

import io.github.mohsenbernaoui.helpdesk.ticket.CategoryRepository;
import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import io.github.mohsenbernaoui.helpdesk.ticket.TicketRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Advice for the agent filing or working a ticket. It changes nothing by itself. */
@RestController
class SuggestionController {

    /** Below this the words point nowhere in particular, so nothing is said. */
    private static final double CONFIDENT = 0.5;
    private static final int LEARN_FROM = 5000;

    record Wording(@NotNull @Size(max = 160) String subject, @NotNull @Size(max = 5000) String description) {
    }

    record Suggestion(Long categoryId, String category, Priority priority) {
    }

    private final TicketRepository tickets;
    private final CategoryRepository categories;
    private final List<Suggester.Labelled> examples = Suggester.read("training/tickets.tsv");
    private volatile Suggester suggester = Suggester.from(examples);

    SuggestionController(TicketRepository tickets, CategoryRepository categories) {
        this.tickets = tickets;
        this.categories = categories;
    }

    /** Learns again from the example sentences and from how real tickets were filed. */
    @Scheduled(fixedDelayString = "${helpdesk.suggest.retrain-interval:10m}")
    void retrain() {
        // A set: the same wording filed the same way many times says nothing more than once.
        var learnt = new LinkedHashSet<>(examples);
        tickets.findWording(Limit.of(LEARN_FROM)).forEach(t -> learnt.add(new Suggester.Labelled(
                t.getCategory(), t.getPriority().name(), t.getSubject() + " " + t.getDescription())));
        suggester = Suggester.from(List.copyOf(learnt));
    }

    /** A POST so that what the customer wrote never lands in an access log. */
    @PostMapping("/api/ticket-suggestions")
    Suggestion suggest(@Valid @RequestBody Wording wording) {
        var model = suggester;
        String text = wording.subject() + " " + wording.description();
        var category = model.category(text)
                .filter(guess -> guess.probability() >= CONFIDENT)
                .flatMap(guess -> categories.findAll().stream()
                        .filter(c -> c.getName().equals(guess.label()))
                        .findFirst());
        var priority = model.priority(text)
                .filter(guess -> guess.probability() >= CONFIDENT)
                .map(guess -> Priority.valueOf(guess.label()));
        return new Suggestion(category.map(c -> c.getId()).orElse(null), category.map(c -> c.getName()).orElse(null),
                priority.orElse(null));
    }

    @GetMapping("/api/tickets/{id}/similar")
    List<TicketRepository.Similar> similar(@PathVariable Long id) {
        var ticket = tickets.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such ticket."));
        return tickets.findSimilarResolved(id, ticket.getSubject() + " " + ticket.getDescription());
    }
}
