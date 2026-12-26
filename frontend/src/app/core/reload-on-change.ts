import { DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { auditTime, filter, switchMap, takeWhile, timer } from 'rxjs';
import { Live } from './live';

/**
 * Reloads a view when the server reports a change. Bursts are folded into one reload, and a reload
 * refused because another is still running is tried again, so the change is never dropped.
 */
export function reloadOnChange(reload: () => boolean, ticketId?: () => number): void {
  inject(Live)
    .changes.pipe(
      filter((c) => !ticketId || c.ticketId === null || c.ticketId === ticketId()),
      auditTime(250),
      switchMap(() => timer(0, 250).pipe(takeWhile(() => !reload()))),
      takeUntilDestroyed(inject(DestroyRef)),
    )
    .subscribe();
}
