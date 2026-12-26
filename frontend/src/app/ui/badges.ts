import { Component, input } from '@angular/core';
import { HlmBadgeImports } from '@spartan-ng/helm/badge';
import { Priority, PRIORITY_LABEL, SlaState, Status, STATUS_LABEL } from '../core/models';

/** Status is always written out; colour only reinforces it. */
@Component({
  selector: 'app-sla-badge',
  imports: [HlmBadgeImports],
  template: `
    @switch (state()) {
      @case ('BREACHED') {
        <span
          hlmBadge
          variant="outline"
          class="border-destructive/40 bg-destructive/10 text-destructive"
          >Breached</span
        >
      }
      @case ('AT_RISK') {
        <span hlmBadge variant="outline" class="border-warning/50 bg-warning/15 text-warning"
          >At risk</span
        >
      }
      @default {
        <span hlmBadge variant="outline">On track</span>
      }
    }
  `,
})
export class SlaBadge {
  readonly state = input.required<SlaState>();
}

@Component({
  selector: 'app-priority-badge',
  imports: [HlmBadgeImports],
  template: `<span hlmBadge [variant]="priority() === 'URGENT' ? 'default' : 'outline'">{{
    label[priority()]
  }}</span>`,
})
export class PriorityBadge {
  readonly priority = input.required<Priority>();
  protected readonly label = PRIORITY_LABEL;
}

@Component({
  selector: 'app-status-badge',
  imports: [HlmBadgeImports],
  template: `<span hlmBadge variant="secondary">{{ label[status()] }}</span>`,
})
export class StatusBadge {
  readonly status = input.required<Status>();
  protected readonly label = STATUS_LABEL;
}
