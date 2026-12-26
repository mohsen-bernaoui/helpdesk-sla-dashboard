import { HttpClient, HttpErrorResponse, httpResource } from '@angular/common/http';
import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { errorMessage } from '../core/errors';
import { Brand } from '../ui/brand';

interface RatingPage {
  subject: string;
  rated: boolean;
  open: boolean;
}

/** What the customer sees. No sign-in: the link itself is the permission. */
@Component({
  selector: 'app-rate',
  imports: [FormsModule, Brand, HlmButtonImports],
  template: `
    <div class="mx-auto max-w-md px-4 py-10">
      <app-brand class="text-primary mb-6" />
      <div class="bg-card rounded-lg border p-6">
        @if (page.error()) {
          <h1 tabindex="-1" class="text-xl font-semibold">This rating link does not work</h1>
          <p class="text-muted-foreground mt-2 text-sm">Check that the whole address was copied.</p>
        } @else if (page.hasValue()) {
          @if (sent()) {
            <h1 tabindex="-1" class="text-xl font-semibold">Thank you for the feedback</h1>
            <p role="status" class="text-muted-foreground mt-2 text-sm">Your rating was saved.</p>
          } @else if (page.value().rated) {
            <h1 tabindex="-1" class="text-xl font-semibold">Already rated</h1>
            <p class="text-muted-foreground mt-2 text-sm">Each ticket can be rated once.</p>
          } @else if (!page.value().open) {
            <h1 tabindex="-1" class="text-xl font-semibold">We are working on it again</h1>
            <p class="text-muted-foreground mt-2 text-sm">
              This ticket was reopened. Use the link again once it is resolved.
            </p>
          } @else {
            <h1 tabindex="-1" class="text-xl font-semibold">How did we do?</h1>
            <p class="text-muted-foreground mt-1 text-sm break-words">{{ page.value().subject }}</p>
            <form class="mt-5 grid gap-4" (ngSubmit)="send()">
              <fieldset>
                <legend class="mb-2 text-sm font-medium">
                  Your rating, 1 is poor and 5 is great
                </legend>
                <div class="grid grid-cols-5 gap-2">
                  @for (n of scores; track n) {
                    <label
                      class="has-checked:bg-primary has-checked:text-primary-foreground has-checked:border-primary has-focus-visible:ring-ring flex h-11 cursor-pointer items-center justify-center rounded-md border font-medium has-focus-visible:ring-2"
                    >
                      <input
                        class="sr-only"
                        type="radio"
                        name="score"
                        [value]="n"
                        [ngModel]="score()"
                        (ngModelChange)="score.set($event)"
                      />
                      {{ n }}
                    </label>
                  }
                </div>
              </fieldset>
              <label class="grid gap-1 text-sm font-medium">
                Anything to add? (optional)
                <textarea
                  class="border-input bg-background rounded-md border p-2 font-normal"
                  rows="3"
                  maxlength="1000"
                  name="comment"
                  [(ngModel)]="comment"
                ></textarea>
              </label>
              @if (error()) {
                <p role="alert" class="text-destructive text-sm">{{ error() }}</p>
              }
              <button hlmBtn type="submit" [disabled]="busy()">
                {{ busy() ? 'Sending…' : 'Send rating' }}
              </button>
            </form>
          }
        } @else {
          <p role="status" class="text-muted-foreground text-sm">Loading</p>
        }
      </div>
    </div>
  `,
})
export class RatePage {
  readonly token = input.required<string>();
  private readonly http = inject(HttpClient);
  private readonly url = () => `/api/public/ratings/${encodeURIComponent(this.token())}`;

  protected readonly page = httpResource<RatingPage>(() => this.url());
  protected readonly scores = [1, 2, 3, 4, 5];
  protected readonly score = signal<number | null>(null);
  protected comment = '';
  protected readonly busy = signal(false);
  protected readonly sent = signal(false);
  protected readonly error = signal('');

  protected send(): void {
    if (this.score() === null) {
      this.error.set('Choose a number from 1 to 5.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.http.post(this.url(), { score: this.score(), comment: this.comment }).subscribe({
      next: () => this.sent.set(true),
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
        // Someone rated or reopened it meanwhile: show the current state.
        if (e.status === 409) this.page.reload();
      },
    });
  }
}
