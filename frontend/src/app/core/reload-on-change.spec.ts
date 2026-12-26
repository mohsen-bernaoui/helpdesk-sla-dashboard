import { TestBed } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { Live } from './live';
import { reloadOnChange } from './reload-on-change';

describe('reloadOnChange', () => {
  const changes = new Subject<{ ticketId: number | null }>();

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ providers: [{ provide: Live, useValue: { changes } }] });
  });

  afterEach(() => vi.useRealTimers());

  it('tries again when a reload is refused because one is already running', () => {
    // A resource returns false while it is still loading, and the change would be lost.
    const reload = vi
      .fn()
      .mockReturnValueOnce(false)
      .mockReturnValueOnce(false)
      .mockReturnValue(true);
    TestBed.runInInjectionContext(() => reloadOnChange(reload));

    changes.next({ ticketId: 1 });
    vi.advanceTimersByTime(2000);

    expect(reload).toHaveBeenCalledTimes(3);
  });

  it('ignores changes to other tickets', () => {
    const reload = vi.fn(() => true);
    TestBed.runInInjectionContext(() => reloadOnChange(reload, () => 7));

    changes.next({ ticketId: 1 });
    changes.next({ ticketId: 7 });
    vi.advanceTimersByTime(2000);

    expect(reload).toHaveBeenCalledTimes(1);
  });
});
