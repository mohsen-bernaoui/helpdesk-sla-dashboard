import { effect, Injectable, signal } from '@angular/core';

const STORAGE_KEY = 'helpdesk.theme';

@Injectable({ providedIn: 'root' })
export class Theme {
  readonly dark = signal(
    (localStorage.getItem(STORAGE_KEY) ??
      (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')) === 'dark',
  );

  constructor() {
    effect(() => document.documentElement.classList.toggle('dark', this.dark()));
  }

  toggle(): void {
    this.dark.update((dark) => !dark);
    localStorage.setItem(STORAGE_KEY, this.dark() ? 'dark' : 'light');
  }
}
