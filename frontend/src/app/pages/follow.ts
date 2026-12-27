import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, DestroyRef, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmTextareaImports } from '@spartan-ng/helm/textarea';
import { errorMessage } from '../core/errors';
import { lastValue } from '../core/last-value';
import { Status } from '../core/models';
import { Brand } from '../ui/brand';

interface CustomerTicket {
  subject: string;
  customerName: string;
  status: Status;
  createdAt: string;
  messages: { fromCustomer: boolean; author: string; body: string; createdAt: string }[];
  canReply: boolean;
  ratingToken: string | null;
}

/** The same states the team sees, said the way a customer would understand them. */
const PROGRESS: Record<Status, string> = {
  OPEN: 'We have received it.',
  IN_PROGRESS: 'We are working on it.',
  WAITING_ON_CUSTOMER: 'We are waiting for your answer.',
  RESOLVED: 'Solved. Reply if it is not.',
  CLOSED: 'Closed.',
};

@Component({
  selector: 'app-follow',
  imports: [DatePipe, FormsModule, RouterLink, Brand, HlmButtonImports, HlmTextareaImports],
  template: `
    <main class="mx-auto max-w-xl px-4 py-10">
      <app-brand class="text-primary mb-6" />
      @if (shown(); as t) {
        <h1 tabindex="-1" class="text-xl font-semibold break-words">{{ t.subject }}</h1>
        <p class="mt-1" role="status">{{ progress[t.status] }}</p>
        <p class="text-muted-foreground text-sm">Opened {{ t.createdAt | date: 'd MMM y, HH:mm' }}</p>

        @if (t.ratingToken) {
          <p class="mt-3">
            <a class="text-primary underline underline-offset-4" [routerLink]="['/rate', t.ratingToken]"
              >Rate the help you got</a
            >
          </p>
        }

        <h2 class="mt-6 mb-2 font-semibold">Messages</h2>
        @if (!t.messages.length) {
          <p class="text-muted-foreground text-sm">No messages yet.</p>
        }
        <ul class="grid gap-3">
          @for (m of t.messages; track $index) {
            <li class="rounded-lg border p-3" [class]="m.fromCustomer ? 'bg-muted ml-6' : 'bg-card mr-6'">
              <p class="text-muted-foreground text-xs">
                <span class="text-foreground font-medium">{{ m.fromCustomer ? 'You' : m.author }}</span>
                · <time [attr.datetime]="m.createdAt">{{ m.createdAt | date: 'd MMM, HH:mm' }}</time>
              </p>
              <p class="mt-1 text-sm break-words whitespace-pre-wrap">{{ m.body }}</p>
            </li>
          }
        </ul>

        @if (t.canReply) {
          <form class="mt-5 grid gap-2" (ngSubmit)="send()">
            <label class="text-sm font-medium" for="reply">Your answer</label>
            <textarea hlmTextarea id="reply" name="reply" rows="4" maxlength="5000" [(ngModel)]="body"></textarea>
            @if (error()) {
              <p role="alert" class="text-destructive text-sm">{{ error() }}</p>
            }
            <button hlmBtn type="submit" class="justify-self-start" [disabled]="busy()">Send message</button>
          </form>
        } @else {
          <p class="text-muted-foreground mt-5 text-sm">This ticket is closed. Contact us to open a new one.</p>
        }
      } @else if (ticket.error()) {
        <h1 tabindex="-1" class="text-xl font-semibold">This ticket link does not work</h1>
        <p class="text-muted-foreground mt-2 text-sm">Check that the whole address was copied.</p>
      } @else {
        <p role="status" class="text-muted-foreground">Loading your ticket…</p>
      }
    </main>
  `,
})
export class FollowPage {
  readonly token = input.required<string>();

  private readonly http = inject(HttpClient);
  private readonly url = () => `/api/public/tickets/${encodeURIComponent(this.token())}`;

  protected readonly ticket = httpResource<CustomerTicket>(() => this.url());
  protected readonly shown = lastValue<CustomerTicket>(this.ticket, () => this.token());
  protected readonly progress = PROGRESS;
  protected body = '';
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  constructor() {
    // Customers have no live connection, so look for new answers now and then while the tab is open.
    const timer = setInterval(() => {
      if (document.visibilityState === 'visible') this.ticket.reload();
    }, 15_000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  protected send(): void {
    if (!this.body.trim()) {
      this.error.set('Write a message first.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.http.post<CustomerTicket>(`${this.url()}/replies`, { body: this.body }).subscribe({
      next: (saved) => {
        this.body = '';
        this.busy.set(false);
        this.ticket.set(saved);
      },
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }
}
