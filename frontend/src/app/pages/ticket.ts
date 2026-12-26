import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, inject, input, linkedSignal, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmAlertImports } from '@spartan-ng/helm/alert';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmNativeSelectImports } from '@spartan-ng/helm/native-select';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { Auth } from '../core/auth';
import { errorMessage } from '../core/errors';
import { Agent, Status, TicketDetail } from '../core/models';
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

  protected readonly busy = signal(false);
  /** Cleared when moving to another ticket. */
  protected readonly actionError = linkedSignal({ source: this.id, computation: () => '' });

  constructor() {
    reloadOnChange(
      () => this.detail.reload(),
      () => Number(this.id()),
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
    this.save(
      this.http.put<TicketDetail>(`/api/tickets/${this.id()}/status`, { status, version }),
      'Status updated',
    );
  }

  protected assign(value: string | null | undefined, version: number): void {
    const assigneeId = value ? Number(value) : null;
    this.save(
      this.http.put<TicketDetail>(`/api/tickets/${this.id()}/assignee`, { assigneeId, version }),
      'Assignee updated',
    );
  }

  protected reload(): void {
    this.actionError.set('');
    this.detail.reload();
  }

  private save(request: ReturnType<HttpClient['put']>, done: string): void {
    this.busy.set(true);
    this.actionError.set('');
    request.subscribe({
      next: (saved) => {
        this.detail.set(saved as TicketDetail);
        this.busy.set(false);
        toast.success(done);
      },
      error: (e) => {
        this.actionError.set(errorMessage(e));
        this.busy.set(false);
      },
    });
  }
}
