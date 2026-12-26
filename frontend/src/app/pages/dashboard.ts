import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient, httpResource } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmEmptyImports } from '@spartan-ng/helm/empty';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { toast } from '@spartan-ng/brain/sonner';
import { Auth } from '../core/auth';
import { errorMessage } from '../core/errors';
import { Alert, Dashboard as Summary, PRIORITY_LABEL, SlaDay } from '../core/models';
import { lastValue } from '../core/last-value';
import { reloadOnChange } from '../core/reload-on-change';
import { LoadError } from '../ui/load-error';
import { SlaTrend } from '../ui/sla-trend';

@Component({
  selector: 'app-dashboard',
  imports: [
    DatePipe,
    DecimalPipe,
    RouterLink,
    LoadError,
    SlaTrend,
    HlmButtonImports,
    HlmEmptyImports,
    HlmSkeletonImports,
  ],
  templateUrl: './dashboard.html',
})
export class Dashboard {
  protected readonly summary = httpResource<Summary>(() => '/api/dashboard');
  protected readonly alerts = httpResource<Alert[]>(() => '/api/alerts?limit=8');
  protected readonly trend = httpResource<SlaDay[]>(() => '/api/reports/sla');
  protected readonly shownTrend = lastValue<SlaDay[]>(this.trend, () => 'trend');
  protected readonly priority = PRIORITY_LABEL;
  protected readonly auth = inject(Auth);
  private readonly http = inject(HttpClient);
  protected readonly exporting = signal(false);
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
    reloadOnChange(() => this.trend.reload());
  }

  /** Fetched with the token, then handed to the browser as a file. */
  protected exportCsv(): void {
    this.exporting.set(true);
    this.http.get('/api/reports/sla.csv', { responseType: 'blob' }).subscribe({
      next: (file) => {
        const link = document.createElement('a');
        link.href = URL.createObjectURL(file);
        link.download = `sla-report-${new Date().toISOString().slice(0, 10)}.csv`;
        link.click();
        URL.revokeObjectURL(link.href);
        this.exporting.set(false);
      },
      error: (e) => {
        this.exporting.set(false);
        toast.error(errorMessage(e));
      },
    });
  }
}
