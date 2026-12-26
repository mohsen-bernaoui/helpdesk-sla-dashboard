package io.github.mohsenbernaoui.helpdesk.sla;

import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class SlaController {

    private static final int THIRTY_DAYS = 43_200;

    record Targets(@Min(1) @Max(THIRTY_DAYS) int firstResponseMinutes,
            @Min(1) @Max(THIRTY_DAYS) int resolutionMinutes) {

        @AssertTrue(message = "Resolution time cannot be shorter than first response time.")
        public boolean isResolutionNotShorter() {
            return resolutionMinutes >= firstResponseMinutes;
        }
    }

    private final SlaPolicyRepository policies;
    private final SlaAlertRepository alerts;

    SlaController(SlaPolicyRepository policies, SlaAlertRepository alerts) {
        this.policies = policies;
        this.alerts = alerts;
    }

    @GetMapping("/api/sla-policies")
    List<SlaPolicy> all() {
        return policies.findAll().stream()
                .sorted(Comparator.comparing(SlaPolicy::getPriority).reversed())
                .toList();
    }

    /** New targets apply to tickets opened from now on; existing deadlines are left as promised. */
    @PutMapping("/api/sla-policies/{priority}")
    @Transactional
    SlaPolicy change(@PathVariable Priority priority, @Valid @RequestBody Targets targets) {
        SlaPolicy policy = policies.findById(priority)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No policy for that priority."));
        policy.change(targets.firstResponseMinutes(), targets.resolutionMinutes());
        return policy;
    }

    @GetMapping("/api/alerts")
    List<AlertView> latest(@RequestParam(defaultValue = "20") int limit) {
        return alerts.latest(Limit.of(Math.clamp(limit, 1, 100)));
    }
}
