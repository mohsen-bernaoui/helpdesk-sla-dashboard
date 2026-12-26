import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { SlaDay } from '../core/models';

const WIDTH = 600;
const HEIGHT = 140;

/** Resolved tickets per day, met deadlines below and missed ones stacked on top. */
@Component({
  selector: 'app-sla-trend',
  imports: [DatePipe],
  template: `
    <div class="mb-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
      <span class="flex items-center gap-1.5"
        ><span class="size-2.5 rounded-sm bg-(--chart-met)" aria-hidden="true"></span>Met
        {{ totals().met }}</span
      >
      <span class="flex items-center gap-1.5"
        ><span class="size-2.5 rounded-sm bg-(--chart-missed)" aria-hidden="true"></span>Missed
        {{ totals().missed }}</span
      >
      <span class="text-muted-foreground ml-auto">Busiest day: {{ view().max }} resolved</span>
    </div>
    <svg
      class="h-36 w-full"
      [attr.viewBox]="'0 0 ' + width + ' ' + height"
      preserveAspectRatio="none"
      role="img"
      [attr.aria-label]="
        totals().met +
        ' tickets met their deadlines and ' +
        totals().missed +
        ' missed them in the last 30 days'
      "
    >
      <line
        class="stroke-border"
        x1="0"
        [attr.x2]="width"
        y1="1"
        y2="1"
        vector-effect="non-scaling-stroke"
      />
      <line
        class="stroke-border"
        x1="0"
        [attr.x2]="width"
        [attr.y1]="height / 2"
        [attr.y2]="height / 2"
        vector-effect="non-scaling-stroke"
      />
      <line
        class="stroke-border"
        x1="0"
        [attr.x2]="width"
        [attr.y1]="height - 1"
        [attr.y2]="height - 1"
        vector-effect="non-scaling-stroke"
      />
      @for (bar of view().bars; track bar.date) {
        <g class="hover:opacity-70">
          <title>{{ bar.date | date: 'd MMM' }}: {{ bar.met }} met, {{ bar.missed }} missed</title>
          <rect
            [attr.x]="bar.x - 2"
            y="0"
            [attr.width]="bar.width + 4"
            [attr.height]="height"
            fill="transparent"
          />
          <rect
            class="fill-(--chart-met)"
            [attr.x]="bar.x"
            [attr.y]="bar.metY"
            [attr.width]="bar.width"
            [attr.height]="bar.metH"
          />
          <rect
            class="fill-(--chart-missed)"
            [attr.x]="bar.x"
            [attr.y]="bar.missedY"
            [attr.width]="bar.width"
            [attr.height]="bar.missedH"
          />
        </g>
      }
    </svg>
    <div class="text-muted-foreground mt-1 flex justify-between text-xs">
      <span>{{ days()[0]?.date | date: 'd MMM' }}</span>
      <span>{{ days().at(-1)?.date | date: 'd MMM' }}</span>
    </div>
    <details class="mt-2 text-xs">
      <summary class="text-muted-foreground cursor-pointer py-1">Show the numbers</summary>
      <div class="max-h-48 overflow-y-auto" tabindex="0" role="region" aria-label="Daily numbers">
        <table class="w-full text-left tabular-nums">
          <caption class="sr-only">
            SLA results per day, last 30 days
          </caption>
          <thead>
            <tr>
              <th scope="col" class="py-1 font-medium">Day (UTC)</th>
              <th scope="col" class="font-medium">Met</th>
              <th scope="col" class="font-medium">Missed</th>
            </tr>
          </thead>
          <tbody>
            @for (day of days(); track day.date) {
              <tr class="border-t">
                <th scope="row" class="py-1 font-normal">{{ day.date | date: 'd MMM' }}</th>
                <td>{{ day.met }}</td>
                <td>{{ day.missed }}</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </details>
  `,
})
export class SlaTrend {
  readonly days = input.required<SlaDay[]>();
  protected readonly width = WIDTH;
  protected readonly height = HEIGHT;

  protected readonly totals = computed(() =>
    this.days().reduce((sum, d) => ({ met: sum.met + d.met, missed: sum.missed + d.missed }), {
      met: 0,
      missed: 0,
    }),
  );

  protected readonly view = computed(() => {
    const days = this.days();
    const max = Math.max(1, ...days.map((d) => d.met + d.missed));
    const slot = WIDTH / Math.max(1, days.length);
    const width = slot * 0.7;
    const bars = days.map((d, i) => {
      const metH = (d.met / max) * (HEIGHT - 4);
      const missedH = (d.missed / max) * (HEIGHT - 4);
      // A 2px gap keeps the two parts apart without relying on colour.
      const gap = d.met && d.missed ? 2 : 0;
      return {
        ...d,
        x: i * slot + (slot - width) / 2,
        width,
        metY: HEIGHT - metH,
        metH,
        missedY: HEIGHT - metH - missedH,
        missedH: Math.max(0, missedH - gap),
      };
    });
    return { bars, max };
  });
}
