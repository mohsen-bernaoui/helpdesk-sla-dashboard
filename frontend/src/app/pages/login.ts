import { Component, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmCardImports } from '@spartan-ng/helm/card';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { Auth } from '../core/auth';
import { errorMessage } from '../core/errors';

@Component({
  selector: 'app-login',
  imports: [
    ReactiveFormsModule,
    HlmButtonImports,
    HlmCardImports,
    HlmFieldImports,
    HlmInputImports,
  ],
  template: `
    <div class="mx-auto mt-10 max-w-sm">
      <div hlmCard>
        <div hlmCardHeader>
          <h1 hlmCardTitle class="text-xl">Sign in to Helpdesk</h1>
          <p hlmCardDescription>Track support tickets against their SLA deadlines.</p>
        </div>
        <div hlmCardContent>
          @if (reason() === 'expired') {
            <p role="status" class="bg-muted mb-4 rounded-md p-3 text-sm">
              Your session ended. Sign in again.
            </p>
          }
          <form [formGroup]="form" (ngSubmit)="submit()" hlmFieldGroup novalidate>
            <div hlmField>
              <label hlmFieldLabel for="username">Username</label>
              <input hlmInput id="username" formControlName="username" autocomplete="username" />
              <hlm-field-error validator="required">Enter your username.</hlm-field-error>
            </div>
            <div hlmField>
              <label hlmFieldLabel for="password">Password</label>
              <input
                hlmInput
                id="password"
                type="password"
                formControlName="password"
                autocomplete="current-password"
              />
              <hlm-field-error validator="required">Enter your password.</hlm-field-error>
            </div>
            @if (error()) {
              <p role="alert" class="text-destructive text-sm">{{ error() }}</p>
            }
            <button hlmBtn type="submit" [disabled]="busy()">
              {{ busy() ? 'Signing in…' : 'Sign in' }}
            </button>
          </form>
          <p class="text-muted-foreground mt-4 text-xs">
            Local demo accounts: <strong>sam</strong> (supervisor) or <strong>amy</strong> (agent),
            password <code>demo1234</code>.
          </p>
        </div>
      </div>
    </div>
  `,
})
export class Login {
  readonly returnUrl = input<string>();
  readonly reason = input<string>();
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);

  protected readonly form = new FormGroup({
    username: new FormControl('', { nonNullable: true, validators: Validators.required }),
    password: new FormControl('', { nonNullable: true, validators: Validators.required }),
  });
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    this.busy.set(true);
    this.error.set('');
    const { username, password } = this.form.getRawValue();
    this.auth.signIn(username.trim(), password).subscribe({
      // navigateByUrl stays inside the app, so returnUrl cannot send anyone elsewhere.
      next: () => void this.router.navigateByUrl(this.returnUrl() ?? '/'),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.busy.set(false);
      },
    });
  }
}
