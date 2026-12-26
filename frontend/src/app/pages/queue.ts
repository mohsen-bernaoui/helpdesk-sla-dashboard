import { httpResource } from '@angular/common/http';
import { Component, computed, inject, input, linkedSignal } from '@angular/core';
import { Params, Router, RouterLink } from '@angular/router';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmEmptyImports } from '@spartan-ng/helm/empty';
import { HlmNativeSelectImports } from '@spartan-ng/helm/native-select';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { HlmTableImports } from '@spartan-ng/helm/table';
import { PRIORITIES, PRIORITY_LABEL, Queue, STATUS_LABEL, Status } from '../core/models';
import { lastValue } from '../core/last-value';
import { reloadOnChange } from '../core/reload-on-change';
import { PriorityBadge, SlaBadge, StatusBadge } from '../ui/badges';
import { LoadError } from '../ui/load-error';
import { TimeLeft } from '../ui/time-left';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-queue',
  imports: [
    RouterLink,
    LoadError,
    TimeLeft,
    PriorityBadge,
    SlaBadge,
    StatusBadge,
    HlmButtonImports,
    HlmEmptyImports,
    HlmNativeSelectImports,
    HlmSkeletonImports,
    HlmTableImports,
  ],
  templateUrl: './queue.html',
})
export class QueuePage {
  // Filters live in the address, so a filtered view can be linked and survives a reload.
  readonly status = input<string>();
  readonly priority = input<string>();
  readonly sla = input<string>();
  readonly mine = input<string>();
  readonly page = input<string>();

  private readonly router = inject(Router);

  protected readonly priorities = PRIORITIES;
  protected readonly priorityLabel = PRIORITY_LABEL;
  protected readonly statuses = Object.entries(STATUS_LABEL) as [Status, string][];

  protected readonly queue = httpResource<Queue>(() => {
    const params: Record<string, string> = {
      status: this.status() || 'ACTIVE',
      page: this.page() || '0',
      size: String(PAGE_SIZE),
    };
    if (this.priority()) params['priority'] = this.priority()!;
    if (this.sla()) params['sla'] = this.sla()!;
    if (this.mine()) params['mine'] = 'true';
    return { url: '/api/tickets', params };
  });

  /** Rows stay on screen while another page loads; changing a filter starts afresh. */
  protected readonly shown = lastValue<Queue>(this.queue, () =>
    [this.status(), this.priority(), this.sla(), this.mine()].join(),
  );

  /** Rows that were not on this page a moment ago, so they can fade in once. */
  protected readonly fresh = linkedSignal<Queue | undefined, Set<number>>({
    source: this.shown,
    computation: (next, previous) => {
      const before = previous?.source;
      if (!next || !before || before.page !== next.page) return new Set();
      const known = new Set(before.items.map((t) => t.id));
      return new Set(next.items.filter((t) => !known.has(t.id)).map((t) => t.id));
    },
  });

  protected readonly filtered = computed(
    () => !!(this.status() || this.priority() || this.sla() || this.mine()),
  );

  protected readonly range = computed(() => {
    const q = this.shown();
    if (!q || q.total === 0) return '';
    const first = q.page * q.size + 1;
    return `${first}–${first + q.items.length - 1} of ${q.total}`;
  });

  constructor() {
    reloadOnChange(() => this.queue.reload());
  }

  protected filter(change: Params): void {
    void this.router.navigate([], {
      queryParams: { page: null, ...change },
      queryParamsHandling: 'merge',
    });
  }

  protected turn(page: number, allowed: boolean): void {
    if (allowed) this.filter({ page: page || null });
  }

  protected clear(): void {
    void this.router.navigate([], { queryParams: {} });
  }
}
