import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-not-found',
  imports: [RouterLink],
  template: `
    <h1 tabindex="-1" class="text-2xl font-semibold focus:outline-none">Page not found</h1>
    <p class="text-muted-foreground mt-1">That address does not exist.</p>
    <a routerLink="/" class="mt-3 inline-block underline underline-offset-4">Go to the dashboard</a>
  `,
})
export class NotFound {}
