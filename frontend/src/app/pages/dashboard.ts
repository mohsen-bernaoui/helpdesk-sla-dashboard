import { DatePipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed } from '@angular/core';
import { RouterLink } from '@angular/router';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmEmptyImports } from '@spartan-ng/helm/empty';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { Alert, Dashboard as Summary, PRIORITY_LABEL } from '../core/models';
import { lastValue } from '../core/last-value';
import { reloadOnChange } from '../core/reload-on-change';
import { LoadError } from '../ui/load-error';

@Component({
  selector: 'app-dashboard',
  imports: [DatePipe, RouterLink, LoadError, HlmButtonImports, HlmEmptyImports, HlmSkeletonImports],
  templateUrl: './dashboard.html',
})
export class Dashboard {
  protected readonly summary = httpResource<Summary>(() => '/api/dashboard');
  protected readonly alerts = httpResource<Alert[]>(() => '/api/alerts?limit=8');
  protected readonly priority = PRIORITY_LABEL;
  protected readonly shown = lastValue<Summary>(this.summary, () => 'dashboard');
  protected readonly shownAlerts = lastValue<Alert[]>(this.alerts, () => 'alerts');

  protected readonly tiles = computed(() => {
    const s = this.shown();
    return s
      ? [
          {
            label: 'Open tickets',
            value: s.open,
            hint: `${s.unassigned} unassigned`,
            query: {},
            tone: '',
          },
          {
            label: 'At risk',
            value: s.atRisk,
            hint: 'Act before they breach',
            query: { sla: 'AT_RISK' },
            tone: s.atRisk ? 'text-warning' : '',
          },
          {
            label: 'Breached',
            value: s.breached,
            hint: 'Still unresolved',
            query: { sla: 'BREACHED' },
            tone: s.breached ? 'text-destructive' : '',
          },
        ]
      : [];
  });

  protected readonly bars = computed(() => {
    const rows = this.shown()?.byPriority ?? [];
    const largest = Math.max(1, ...rows.map((r) => r.tickets));
    return rows.map((r) => ({ ...r, share: (r.tickets / largest) * 100 }));
  });

  constructor() {
    reloadOnChange(() => this.summary.reload());
    reloadOnChange(() => this.alerts.reload());
  }
}
