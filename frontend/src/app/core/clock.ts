import { Injectable, signal } from '@angular/core';

/** One shared tick for every countdown on screen. */
@Injectable({ providedIn: 'root' })
export class Clock {
  private readonly time = signal(Date.now());
  readonly now = this.time.asReadonly();

  constructor() {
    setInterval(() => this.time.set(Date.now()), 1000);
  }
}
