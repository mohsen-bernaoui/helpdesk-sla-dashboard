package io.github.mohsenbernaoui.helpdesk.sla;

import io.github.mohsenbernaoui.helpdesk.ticket.Priority;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

@Entity
public class SlaPolicy {

    @Id
    @Enumerated(EnumType.STRING)
    private Priority priority;
    private int firstResponseMinutes;
    private int resolutionMinutes;

    protected SlaPolicy() {
    }

    public SlaPolicy(Priority priority, int firstResponseMinutes, int resolutionMinutes) {
        this.priority = priority;
        this.firstResponseMinutes = firstResponseMinutes;
        this.resolutionMinutes = resolutionMinutes;
    }

    public void change(int firstResponseMinutes, int resolutionMinutes) {
        this.firstResponseMinutes = firstResponseMinutes;
        this.resolutionMinutes = resolutionMinutes;
    }

    public Priority getPriority() { return priority; }
    public int getFirstResponseMinutes() { return firstResponseMinutes; }
    public int getResolutionMinutes() { return resolutionMinutes; }
}
