import { Component } from '@angular/core';

/** A burning fuse: the time a ticket has left. */
@Component({
  selector: 'app-brand',
  host: { class: 'flex items-center gap-2 font-semibold' },
  template: `
    <svg viewBox="0 0 24 24" class="size-6 shrink-0" aria-hidden="true">
      <rect width="24" height="24" rx="6" fill="currentColor" opacity="0.14" />
      <path d="M5 12h9" stroke="currentColor" stroke-width="3" stroke-linecap="round" />
      <path
        d="M15.5 12H19"
        stroke="currentColor"
        stroke-width="3"
        stroke-linecap="round"
        opacity="0.35"
      />
      <circle cx="14.5" cy="12" r="2.6" fill="#f2a33c" />
    </svg>
    Helpdesk
  `,
})
export class Brand {}
