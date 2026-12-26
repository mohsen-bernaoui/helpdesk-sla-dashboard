import {
  afterNextRender,
  Component,
  ElementRef,
  inject,
  Injector,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmToasterImports } from '@spartan-ng/helm/sonner';
import { HlmSwitch, HlmSwitchImports } from '@spartan-ng/helm/switch';
import { filter, skip } from 'rxjs';
import { Auth } from './core/auth';
import { errorMessage } from './core/errors';
import { Live } from './core/live';
import { Alert } from './core/models';
import { Theme } from './core/theme';

@Component({
  selector: 'app-root',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    HlmButtonImports,
    HlmSwitchImports,
    HlmToasterImports,
  ],
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(Auth);
  protected readonly live = inject(Live);
  protected readonly theme = inject(Theme);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly main = viewChild<ElementRef<HTMLElement>>('main');

  /** Read out immediately by screen readers; used for breaches only. */
  protected readonly announcement = signal('');

  protected readonly links = [
    { path: '/', label: 'Dashboard', exact: true },
    { path: '/tickets', label: 'Queue', exact: false },
    { path: '/sla', label: 'SLA targets', exact: false },
  ];

  constructor() {
    this.live.alerts.pipe(takeUntilDestroyed()).subscribe((alert) => this.announce(alert));
    // After moving to another page, put focus on its heading. Not on first load, and not for filter changes.
    let path = '';
    this.router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        filter((e) => {
          const next = e.urlAfterRedirects.split('?')[0];
          const moved = next !== path;
          path = next;
          return moved;
        }),
        skip(1),
        takeUntilDestroyed(),
      )
      .subscribe(() =>
        afterNextRender(
          () => this.main()?.nativeElement.querySelector<HTMLElement>('h1')?.focus(),
          {
            injector: this.injector,
          },
        ),
      );
  }

  protected skipToContent(): void {
    this.main()?.nativeElement.focus();
  }

  protected setAvailable(toggle: HlmSwitch, available: boolean): void {
    this.auth.setAvailable(available).subscribe({
      next: () =>
        toast.success(
          available ? 'New tickets can be assigned to you' : 'You will not get new tickets',
        ),
      error: (e) => {
        // Show what the server still has.
        toggle.checked.set(!available);
        toast.error(errorMessage(e));
      },
    });
  }

  private announce(alert: Alert): void {
    const clock = alert.clock === 'FIRST_RESPONSE' ? 'First response' : 'Resolution';
    const title = `Ticket #${alert.ticketId}: ${clock.toLowerCase()} ${alert.level === 'BREACHED' ? 'breached' : 'at risk'}`;
    const options = {
      description: alert.subject,
      action: {
        label: 'View',
        onClick: () => void this.router.navigate(['/tickets', alert.ticketId]),
      },
    };
    if (alert.level === 'BREACHED') {
      this.announcement.set(`${title}. ${alert.subject}`);
      toast.error(title, options);
    } else {
      toast.warning(title, options);
    }
  }
}
