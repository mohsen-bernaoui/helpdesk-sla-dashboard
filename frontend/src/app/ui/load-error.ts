import { Component, input, output } from '@angular/core';
import { HlmAlertImports } from '@spartan-ng/helm/alert';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { errorMessage } from '../core/errors';

@Component({
  selector: 'app-load-error',
  imports: [HlmAlertImports, HlmButtonImports],
  template: `
    <div hlmAlert variant="destructive">
      <p hlmAlertTitle>{{ title() }}</p>
      <p hlmAlertDescription>{{ message(error()) }}</p>
      <div class="col-start-2 mt-2">
        <button hlmBtn variant="outline" size="sm" type="button" (click)="retry.emit()">
          Try again
        </button>
      </div>
    </div>
  `,
})
export class LoadError {
  readonly title = input.required<string>();
  readonly error = input.required<unknown>();
  readonly retry = output<void>();
  protected readonly message = errorMessage;
}
