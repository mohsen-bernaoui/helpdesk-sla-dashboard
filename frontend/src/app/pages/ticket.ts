import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse, httpResource } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmAlertImports } from '@spartan-ng/helm/alert';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmNativeSelect, HlmNativeSelectImports } from '@spartan-ng/helm/native-select';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { Auth } from '../core/auth';
import { errorMessage } from '../core/errors';
import { lastValue } from '../core/last-value';
import { Agent, SimilarTicket, Status, TicketDetail, TicketSummary } from '../core/models';
import { reloadOnChange } from '../core/reload-on-change';
import { PriorityBadge, SlaBadge, StatusBadge } from '../ui/badges';
import { LoadError } from '../ui/load-error';
import { TimeLeft } from '../ui/time-left';
import { Conversation } from './conversation';

@Component({
  selector: 'app-ticket',
  imports: [
    DatePipe,
    RouterLink,
    Conversation,
    LoadError,
    TimeLeft,
    PriorityBadge,
    SlaBadge,
    StatusBadge,
    HlmAlertImports,
    HlmButtonImports,
    HlmNativeSelectImports,
    HlmSkeletonImports,
  ],
  templateUrl: './ticket.html',
})
export class TicketPage {
  readonly id = input.required<string>();

  private readonly http = inject(HttpClient);
  protected readonly auth = inject(Auth);

  protected readonly detail = httpResource<TicketDetail>(
    () => `/api/tickets/${encodeURIComponent(this.id())}`,
  );
  protected readonly agents = httpResource<Agent[]>(() =>
    this.auth.isSupervisor() ? '/api/users/agents' : undefined,
  );

  protected readonly similar = httpResource<SimilarTicket[]>(
    () => `/api/tickets/${encodeURIComponent(this.id())}/similar`,
  );

  protected readonly shown = lastValue<TicketDetail>(this.detail, () => this.id());
  protected readonly heading = computed(() => {
    const d = this.shown();
    if (d) return `#${d.ticket.id} ${d.ticket.subject}`;
    return this.missing() ? 'Ticket not found' : 'Ticket';
  });
  private readonly title = viewChild<ElementRef<HTMLElement>>('title');
  private readonly injector = inject(Injector);
  protected readonly busy = signal(false);
  /** Cleared when moving to another ticket. */
  protected readonly actionError = linkedSignal({ source: this.id, computation: () => '' });

  constructor() {
    reloadOnChange(
      () => this.detail.reload(),
      () => Number(this.id()),
    );
  }

  protected rateUrl(token: string): string {
    return `${location.origin}/rate/${token}`;
  }

  protected followUrl(token: string): string {
    return `${location.origin}/follow/${token}`;
  }

  protected copy(url: string): void {
    navigator.clipboard.writeText(url).then(
      () => toast.success('Link copied'),
      () => toast.error('Could not copy. Open the page and copy its address.'),
    );
  }

  protected actionLabel(from: Status, to: Status): string {
    if (to === 'IN_PROGRESS') {
      return from === 'RESOLVED'
        ? 'Reopen ticket'
        : from === 'WAITING_ON_CUSTOMER'
          ? 'Resume work'
          : 'Start work';
    }
    return to === 'WAITING_ON_CUSTOMER'
      ? 'Wait on customer'
      : to === 'RESOLVED'
        ? 'Resolve ticket'
        : 'Close ticket';
  }

  protected missing(): boolean {
    const error = this.detail.error();
    return error instanceof HttpErrorResponse && (error.status === 404 || error.status === 400);
  }

  protected setStatus(status: Status, version: number): void {
    if (this.busy()) return;
    const body = { status, version };
    this.save(
      this.http.put<TicketDetail>(`/api/tickets/${this.id()}/status`, body),
      'Status updated',
    );
  }

  protected assign(
    select: HlmNativeSelect,
    value: string | null | undefined,
    ticket: TicketSummary,
  ): void {
    const body = { assigneeId: value ? Number(value) : null, version: ticket.version };
    this.save(
      this.http.put<TicketDetail>(`/api/tickets/${this.id()}/assignee`, body),
      'Assignee updated',
      // If the server refuses, the list must show who is really assigned.
      () => select.value.set(ticket.assigneeId ? '' + ticket.assigneeId : ''),
    );
  }

  protected applySaved(saved: TicketDetail): void {
    if (saved.ticket.id !== Number(this.id())) return;
    this.detail.set(saved);
    // set() cancels a reload that may have been bringing somebody else's newer change.
    this.detail.reload();
  }

  protected reload(): void {
    this.actionError.set('');
    this.detail.reload();
  }

  private save(request: Observable<TicketDetail>, done: string, undo?: () => void): void {
    const id = this.id();
    this.busy.set(true);
    this.actionError.set('');
    request.subscribe({
      next: (saved) => {
        this.busy.set(false);
        this.applySaved(saved);
        toast.success(done);
        // The pressed button may be gone now; don't leave the keyboard nowhere.
        afterNextRender(
          () => {
            if (document.activeElement === document.body) this.title()?.nativeElement.focus();
          },
          { injector: this.injector },
        );
      },
      error: (e) => {
        this.busy.set(false);
        // The reader may have moved to another ticket while this was in flight.
        if (id !== this.id()) return;
        undo?.();
        this.actionError.set(errorMessage(e));
      },
    });
  }
}
