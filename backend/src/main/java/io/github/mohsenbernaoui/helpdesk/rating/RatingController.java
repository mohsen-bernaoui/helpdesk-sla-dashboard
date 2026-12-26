package io.github.mohsenbernaoui.helpdesk.rating;

import io.github.mohsenbernaoui.helpdesk.live.TicketChanged;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Open without signing in: holding the unguessable link is the permission. It reveals only the subject. */
@RestController
class RatingController {

    record Page(String subject, boolean rated, boolean open) {
    }

    record Score(@NotNull @Min(1) @Max(5) Integer score, @Size(max = 1000) String comment) {
    }

    private final Ratings ratings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    RatingController(Ratings ratings, ApplicationEventPublisher events, Clock clock) {
        this.ratings = ratings;
        this.events = events;
        this.clock = clock;
    }

    @GetMapping("/api/public/ratings/{token}")
    Page page(@PathVariable String token) {
        var request = find(token);
        return new Page(request.subject(), request.score() != null,
                request.status().equals("RESOLVED") || request.status().equals("CLOSED"));
    }

    @PostMapping("/api/public/ratings/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void rate(@PathVariable String token, @Valid @RequestBody Score body) {
        var request = find(token);
        var comment = body.comment() == null || body.comment().isBlank() ? null
                : body.comment().replace("\u0000", "").strip();
        if (!ratings.record(token, body.score(), comment, clock.instant())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This ticket was already rated, or it has been reopened.");
        }
        events.publishEvent(new TicketChanged(request.ticketId()));
    }

    private Ratings.Request find(String token) {
        return ratings.byToken(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "This rating link is not valid."));
    }
}
