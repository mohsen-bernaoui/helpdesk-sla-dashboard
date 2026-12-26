import { Component, computed, inject, input } from '@angular/core';
import { Clock } from '../core/clock';
import { TicketSummary } from '../core/models';
import { remaining, timingOf } from '../core/sla-time';

@Component({
  selector: 'app-time-left',
  template: `
    @if (view(); as v) {
      <span class="block tabular-nums font-medium" [class]="v.tone">{{ v.text }}</span>
      @if (v.clock) {
        <span class="text-muted-foreground block text-xs">{{ v.clock }}</span>
      }
    }
  `,
})
export class TimeLeft {
  readonly ticket = input.required<TicketSummary>();
  private readonly clock = inject(Clock);

  protected readonly view = computed(() => {
    const timing = timingOf(this.ticket());
    if (timing.kind === 'paused') {
      return { text: 'Paused', tone: 'text-muted-foreground', clock: 'Waiting on customer' };
    }
    if (timing.kind === 'finished') {
      return timing.missed
        ? { text: 'Missed a deadline', tone: 'text-destructive', clock: '' }
        : { text: 'Met its deadlines', tone: 'text-success', clock: '' };
    }
    const now = this.clock.now();
    const tone =
      now > timing.dueAt
        ? 'text-destructive'
        : this.ticket().slaState === 'AT_RISK'
          ? 'text-warning'
          : '';
    return { text: remaining(timing.dueAt, now), tone, clock: timing.clock };
  });
}
