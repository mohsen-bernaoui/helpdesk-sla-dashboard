import { httpResource } from '@angular/common/http';
import { Component, computed, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmFieldImports } from '@spartan-ng/helm/field';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { Auth } from '../core/auth';
import { errorMessage } from '../core/errors';
import { DemoAccount } from '../core/models';
import { Brand } from '../ui/brand';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, Brand, HlmButtonImports, HlmFieldImports, HlmInputImports],
  template: `
    <div class="grid min-h-dvh lg:grid-cols-2">
      <div
        class="bg-sidebar text-sidebar-foreground flex flex-col gap-8 px-6 py-8 lg:justify-between lg:px-12"
      >
        <app-brand class="text-sidebar-accent-foreground" />
        <div class="max-w-md">
          <p class="text-sidebar-accent-foreground text-2xl leading-snug font-semibold lg:text-3xl">
            See which ticket needs you next, before its deadline passes.
          </p>
          <ul class="mt-6 hidden gap-3 text-sm lg:grid">
            <li>New tickets go to the least busy available agent on the right team.</li>
            <li>The resolution clock pauses while you wait on the customer.</li>
            <li>Everyone signed in sees changes and alerts without reloading.</li>
          </ul>
        </div>
        <p class="hidden text-xs lg:block">Spring Boot, Angular, WebSockets, Redis, PostgreSQL</p>
      </div>

      <div class="flex items-center justify-center px-6 py-10">
        <div class="w-full max-w-sm">
          <h1 class="text-2xl font-semibold">Sign in to Helpdesk</h1>
          @if (reason() === 'expired') {
            <p role="status" class="bg-muted mt-4 rounded-md p-3 text-sm">
              Your session ended. Sign in again.
            </p>
          }
          @if (accounts().length) {
            <div class="mt-5">
              <p class="text-muted-foreground mb-2 text-sm">Try the demo, no typing needed:</p>
              <div class="grid grid-cols-2 gap-2">
                @for (account of accounts(); track account.username) {
                  <button
                    hlmBtn
                    type="button"
                    class="h-auto flex-col items-start py-2"
                    [variant]="$first ? 'default' : 'outline'"
                    [disabled]="busy()"
                    (click)="enter(account.username, account.password)"
                  >
                    <span>Enter as {{ account.label.toLowerCase() }}</span>
                    <span class="text-xs font-normal opacity-80">{{ account.name }}</span>
                  </button>
                }
              </div>
            </div>
            <p class="text-muted-foreground mt-6 mb-3 border-t pt-4 text-sm">Or use a username:</p>
          }
          <form
            [formGroup]="form"
            (ngSubmit)="submit()"
            hlmFieldGroup
            novalidate
            [class.mt-5]="!accounts().length"
          >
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
            <button hlmBtn type="submit" variant="secondary" [disabled]="busy()">
              {{ busy() ? 'Signing in…' : 'Sign in' }}
            </button>
          </form>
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

  /** Only a demo server answers this; anywhere else the buttons simply do not appear. */
  private readonly demo = httpResource<DemoAccount[]>(() => '/api/auth/demo');
  protected readonly accounts = computed(() => (this.demo.hasValue() ? this.demo.value() : []));

  protected readonly form = new FormGroup({
    username: new FormControl('', { nonNullable: true, validators: Validators.required }),
    password: new FormControl('', { nonNullable: true, validators: Validators.required }),
  });
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid) return;
    const { username, password } = this.form.getRawValue();
    this.enter(username.trim(), password);
  }

  protected enter(username: string, password: string): void {
    this.busy.set(true);
    this.error.set('');
    this.auth.signIn(username, password).subscribe({
      // navigateByUrl stays inside the app, so returnUrl cannot send anyone elsewhere.
      next: () => void this.router.navigateByUrl(this.returnUrl() ?? '/'),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.busy.set(false);
      },
    });
  }
}
