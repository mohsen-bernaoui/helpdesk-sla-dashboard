import { DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { auditTime, filter } from 'rxjs';
import { Live } from './live';

/** Reloads a view when the server reports a change. Bursts are folded into one reload. */
export function reloadOnChange(reload: () => void, ticketId?: () => number): void {
  inject(Live)
    .changes.pipe(
      filter((c) => !ticketId || c.ticketId === null || c.ticketId === ticketId()),
      auditTime(250),
      takeUntilDestroyed(inject(DestroyRef)),
    )
    .subscribe(() => reload());
}
