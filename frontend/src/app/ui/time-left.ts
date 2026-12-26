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
      @if (v.used !== null) {
        <span class="bg-muted mt-1 block h-1 w-28 overflow-hidden rounded-full" aria-hidden="true">
          <span
            class="block h-full rounded-full bg-current"
            [class]="v.tone || 'text-primary'"
            [style.width.%]="v.used"
          ></span>
        </span>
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
      return {
        text: 'Paused',
        tone: 'text-muted-foreground',
        clock: 'Waiting on customer',
        used: null,
      };
    }
    if (timing.kind === 'finished') {
      return timing.missed
        ? { text: 'Missed a deadline', tone: 'text-destructive', clock: '', used: null }
        : { text: 'Met its deadlines', tone: 'text-success', clock: '', used: null };
    }
    const now = this.clock.now();
    const tone =
      now > timing.dueAt
        ? 'text-destructive'
        : this.ticket().slaState === 'AT_RISK'
          ? 'text-warning'
          : '';
    const opened = Date.parse(this.ticket().createdAt);
    // Share of the window already gone, for the bar.
    const used = Math.min(
      100,
      Math.max(2, ((now - opened) / Math.max(1, timing.dueAt - opened)) * 100),
    );
    return { text: remaining(timing.dueAt, now), tone, clock: timing.clock, used };
  });
}
