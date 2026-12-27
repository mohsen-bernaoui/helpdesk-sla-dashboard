import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  Component,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import {
  FormControl,
  FormGroup,
  FormGroupDirective,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmTextareaImports } from '@spartan-ng/helm/textarea';
import { errorMessage } from '../core/errors';
import { TicketDetail } from '../core/models';

@Component({
  selector: 'app-conversation',
  imports: [DatePipe, ReactiveFormsModule, HlmButtonImports, HlmFieldImports, HlmTextareaImports],
  template: `
    <section aria-labelledby="conversation-heading">
      <h2 id="conversation-heading" class="mb-2 font-semibold">Conversation</h2>
      @if (detail().comments.length === 0) {
        <p class="text-muted-foreground text-sm">No replies yet.</p>
      }
      <ul class="grid grid-cols-1 gap-3">
        @for (comment of detail().comments; track comment.id) {
          <li
            class="fade-in rounded-lg border p-3"
            [class]="comment.internal ? 'bg-muted border-dashed' : 'bg-card'"
          >
            <p class="text-muted-foreground text-xs">
              <span class="text-foreground font-medium">{{ comment.author }}</span>
              ·
              {{ comment.fromCustomer ? 'From the customer' : comment.internal ? 'Internal note' : 'Reply' }}
              ·
              <time [attr.datetime]="comment.createdAt">{{
                comment.createdAt | date: 'd MMM, HH:mm'
              }}</time>
            </p>
            <p class="mt-1 text-sm break-words whitespace-pre-wrap">{{ comment.body }}</p>
          </li>
        }
      </ul>

      @if (detail().ticket.status !== 'CLOSED') {
        <form [formGroup]="form" (ngSubmit)="send()" class="mt-4 grid gap-2" novalidate>
          <div hlmField>
            <label hlmFieldLabel for="body">{{
              form.controls.internal.value ? 'Internal note' : 'Reply to customer'
            }}</label>
            <textarea
              hlmTextarea
              id="body"
              rows="4"
              formControlName="body"
              maxlength="5000"
              [readonly]="busy()"
            ></textarea>
            <hlm-field-error>Write a message before sending.</hlm-field-error>
          </div>
          @if (error()) {
            <p role="alert" class="text-destructive text-sm">{{ error() }}</p>
          }
          <div class="flex flex-wrap items-center justify-between gap-2">
            <label class="flex items-center gap-2 text-sm">
              <input type="checkbox" class="accent-foreground size-4" formControlName="internal" />
              Internal note (the customer does not see it)
            </label>
            <button
              hlmBtn
              type="submit"
              class="aria-disabled:opacity-50"
              [attr.aria-disabled]="busy()"
            >
              {{ form.controls.internal.value ? 'Add note' : 'Send reply' }}
            </button>
          </div>
        </form>
      }
    </section>
  `,
})
export class Conversation {
  readonly detail = input.required<TicketDetail>();
  readonly saved = output<TicketDetail>();

  private readonly http = inject(HttpClient);
  private readonly formDirective = viewChild(FormGroupDirective);

  protected readonly form = new FormGroup({
    body: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/\S/)],
    }),
    internal: new FormControl(false, { nonNullable: true }),
  });
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  private ticketId: number | undefined;

  constructor() {
    // A half-written reply belongs to one ticket; live reloads of that ticket keep it.
    effect(() => {
      const id = this.detail().ticket.id;
      untracked(() => {
        if (this.ticketId !== undefined && this.ticketId !== id) this.reset();
        this.ticketId = id;
      });
    });
  }

  protected send(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    const note = this.form.controls.internal.value;
    this.http
      .post<TicketDetail>(
        `/api/tickets/${this.detail().ticket.id}/comments`,
        this.form.getRawValue(),
      )
      .subscribe({
        next: (detail) => {
          this.reset();
          this.busy.set(false);
          this.saved.emit(detail);
          toast.success(note ? 'Note added' : 'Reply sent');
        },
        error: (e) => {
          this.error.set(errorMessage(e));
          this.busy.set(false);
        },
      });
  }

  private reset(): void {
    // resetForm also clears the submitted flag, so the empty box is not marked as an error.
    this.formDirective()?.resetForm({ body: '', internal: false });
    this.error.set('');
  }
}
