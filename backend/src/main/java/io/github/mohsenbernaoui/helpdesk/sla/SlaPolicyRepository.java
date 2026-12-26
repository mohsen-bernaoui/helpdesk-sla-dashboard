package io.github.mohsenbernaoui.helpdesk.sla;

import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, Priority> {
}
