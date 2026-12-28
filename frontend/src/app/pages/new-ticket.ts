import { HttpClient, httpResource } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { toast } from '@spartan-ng/brain/sonner';
import { catchError, debounceTime, distinctUntilChanged, map, of, switchMap } from 'rxjs';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmNativeSelectImports } from '@spartan-ng/helm/native-select';
import { HlmTextareaImports } from '@spartan-ng/helm/textarea';
import { errorMessage, fieldErrors } from '../core/errors';
import {
  Category,
  PRIORITIES,
  PRIORITY_LABEL,
  Priority,
  Suggestion,
  TicketDetail,
} from '../core/models';
import { LoadError } from '../ui/load-error';

const text = (max: number) =>
  new FormControl('', {
    nonNullable: true,
    validators: [
      Validators.required,
      Validators.pattern(/[\s\S]*\S[\s\S]*/),
      Validators.maxLength(max),
    ],
  });

@Component({
  selector: 'app-new-ticket',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    LoadError,
    HlmButtonImports,
    HlmFieldImports,
    HlmInputImports,
    HlmNativeSelectImports,
    HlmTextareaImports,
  ],
  templateUrl: './new-ticket.html',
})
export class NewTicket {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  protected readonly categories = httpResource<Category[]>(() => '/api/categories');
  protected readonly priorities = PRIORITIES;
  protected readonly priorityLabel = PRIORITY_LABEL;

  protected readonly form = new FormGroup({
    subject: text(160),
    description: text(5000),
    customerName: text(100),
    customerEmail: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(160)],
    }),
    categoryId: new FormControl('', { nonNullable: true, validators: Validators.required }),
    priority: new FormControl<Priority>('MEDIUM', { nonNullable: true }),
  });
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  private readonly suggestion = toSignal(
    this.form.valueChanges.pipe(
      map(() => this.form.getRawValue()),
      map(({ subject, description }) => ({
        subject: subject.trim(),
        description: description.trim(),
      })),
      debounceTime(500),
      distinctUntilChanged(
        (a, b) => a.subject === b.subject && a.description === b.description,
      ),
      switchMap((wording) =>
        wording.subject.length + wording.description.length < 10
          ? of(null)
          : // Advice only: if it cannot be had, the form works as before.
            this.http
              .post<Suggestion>('/api/ticket-suggestions', wording)
              .pipe(catchError(() => of(null))),
      ),
    ),
    { initialValue: null },
  );

  /** The suggestion, while it still says something the form does not. */
  protected pending(): Suggestion | null {
    const found = this.suggestion();
    // Nothing to offer until the categories are there to choose from.
    if (!found || !this.categories.hasValue()) return null;
    const { categoryId, priority } = this.form.getRawValue();
    const differs =
      (found.categoryId !== null && String(found.categoryId) !== categoryId) ||
      (found.priority !== null && found.priority !== priority);
    return differs ? found : null;
  }

  protected describe({ category, priority }: Suggestion): string {
    return [category, priority && `${PRIORITY_LABEL[priority].toLowerCase()} priority`]
      .filter(Boolean)
      .join(', ');
  }

  protected use({ categoryId, priority }: Suggestion): void {
    if (categoryId !== null) this.form.controls.categoryId.setValue(String(categoryId));
    if (priority !== null) this.form.controls.priority.setValue(priority);
    // The button goes away, so focus moves to what it filled in.
    document.getElementById('category')?.focus();
  }

  protected create(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      document
        .querySelector<HTMLElement>(
          'form input.ng-invalid, form textarea.ng-invalid, form hlm-native-select.ng-invalid select',
        )
        ?.focus();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const value = this.form.getRawValue();
    this.http
      .post<TicketDetail>('/api/tickets', { ...value, categoryId: Number(value.categoryId) })
      .subscribe({
        next: ({ ticket }) => {
          toast.success(`Ticket #${ticket.id} created`, {
            description: ticket.assignee
              ? `Assigned to ${ticket.assignee}`
              : `Nobody in ${ticket.team} is available, so it is unassigned`,
          });
          void this.router.navigate(['/tickets', ticket.id]);
        },
        error: (e) => {
          const fields = Object.values(fieldErrors(e));
          this.error.set([errorMessage(e), ...fields].join(' '));
          this.busy.set(false);
        },
      });
  }
}
