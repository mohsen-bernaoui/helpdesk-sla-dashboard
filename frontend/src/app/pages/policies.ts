import { HttpClient, httpResource } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { toast } from '@spartan-ng/brain/sonner';
import { HlmButtonImports } from '@spartan-ng/helm/button';
import { HlmInputImports } from '@spartan-ng/helm/input';
import { HlmSkeletonImports } from '@spartan-ng/helm/skeleton';
import { Auth } from '../core/auth';
import { errorMessage, fieldErrors } from '../core/errors';
import { PRIORITY_LABEL, SlaPolicy } from '../core/models';
import { minutesLabel } from '../core/sla-time';
import { LoadError } from '../ui/load-error';

@Component({
  selector: 'app-policies',
  imports: [LoadError, HlmButtonImports, HlmInputImports, HlmSkeletonImports],
  template: `
    <h1 tabindex="-1" class="text-2xl font-semibold focus:outline-none">SLA targets</h1>
    <p class="text-muted-foreground mt-1 mb-4 max-w-2xl text-sm">
      Time allowed per priority, in minutes of calendar time. Changes apply to tickets opened from
      now on.
      {{ auth.isSupervisor() ? '' : 'Only a supervisor can change them.' }}
    </p>

    @if (policies.error()) {
      <app-load-error
        title="The targets did not load"
        [error]="policies.error()"
        (retry)="policies.reload()"
      />
    } @else if (!policies.hasValue()) {
      <div role="status">
        <span class="sr-only">Loading targets</span>
        <div hlmSkeleton class="h-64 w-full max-w-2xl"></div>
      </div>
    } @else {
      <ul class="bg-card max-w-2xl divide-y rounded-lg border">
        @for (policy of policies.value(); track policy.priority) {
          <li class="p-4">
            <form
              class="flex flex-wrap items-end gap-3"
              (submit)="$event.preventDefault(); save(policy, first.value, resolution.value)"
            >
              <h2 class="w-20 self-center font-semibold">{{ label[policy.priority] }}</h2>
              <label class="grid gap-1 text-xs font-medium">
                First response
                <input
                  #first
                  hlmInput
                  type="number"
                  min="1"
                  max="43200"
                  required
                  class="w-28"
                  [value]="policy.firstResponseMinutes"
                  [readOnly]="!auth.isSupervisor()"
                  (input)="redraw()"
                />
                <span class="text-muted-foreground font-normal">{{ spell(+first.value) }}</span>
              </label>
              <label class="grid gap-1 text-xs font-medium">
                Resolution
                <input
                  #resolution
                  hlmInput
                  type="number"
                  min="1"
                  max="43200"
                  required
                  class="w-28"
                  [value]="policy.resolutionMinutes"
                  [readOnly]="!auth.isSupervisor()"
                  (input)="redraw()"
                />
                <span class="text-muted-foreground font-normal">{{
                  spell(+resolution.value)
                }}</span>
              </label>
              @if (auth.isSupervisor()) {
                <button
                  hlmBtn
                  variant="outline"
                  type="submit"
                  class="mb-5"
                  [disabled]="busy()"
                  [attr.aria-label]="'Save ' + label[policy.priority] + ' targets'"
                >
                  Save
                </button>
              }
            </form>
            @if (failed()?.priority === policy.priority) {
              <p role="alert" class="text-destructive mt-2 text-sm">{{ failed()!.message }}</p>
            }
          </li>
        }
      </ul>
    }
  `,
})
export class Policies {
  private readonly http = inject(HttpClient);
  protected readonly auth = inject(Auth);
  protected readonly policies = httpResource<SlaPolicy[]>(() => '/api/sla-policies');
  protected readonly label = PRIORITY_LABEL;
  protected readonly busy = signal(false);
  protected readonly failed = signal<{ priority: string; message: string } | null>(null);
  protected readonly spell = (minutes: number) =>
    minutes > 0 ? minutesLabel(Math.floor(minutes)) : '';

  /** Handling the event is enough for the hint under each box to be worked out again. */
  protected redraw(): void {}

  protected save(policy: SlaPolicy, first: string, resolution: string): void {
    this.busy.set(true);
    this.failed.set(null);
    const body = { firstResponseMinutes: Number(first), resolutionMinutes: Number(resolution) };
    this.http.put<SlaPolicy>(`/api/sla-policies/${policy.priority}`, body).subscribe({
      next: () => {
        this.busy.set(false);
        this.policies.reload();
        toast.success(`${this.label[policy.priority]} targets saved`);
      },
      error: (e) => {
        this.busy.set(false);
        const fields = Object.values(fieldErrors(e)).join(' ');
        this.failed.set({ priority: policy.priority, message: fields || errorMessage(e) });
      },
    });
  }
}
