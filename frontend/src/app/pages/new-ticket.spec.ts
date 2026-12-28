import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NewTicket } from './new-ticket';

describe('NewTicket suggestion', () => {
  afterEach(() => vi.useRealTimers());

  it('offers what the wording points to and fills the fields only when asked', async () => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(NewTicket);
    const server = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    server.expectOne('/api/categories').flush([{ id: 3, name: 'Login problem', team: 'Accounts' }]);
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    const field = (id: string) => page.querySelector<HTMLInputElement>(`#${id}`)!;

    field('subject').value = 'Cannot sign in';
    field('subject').dispatchEvent(new Event('input'));
    vi.advanceTimersByTime(500);
    server
      .expectOne('/api/ticket-suggestions')
      .flush({ categoryId: 3, category: 'Login problem', priority: 'HIGH' });
    fixture.detectChanges();

    expect(page.textContent).toContain('Login problem, high priority');
    expect(field('category').value).toBe('');
    expect(field('priority').value).toBe('MEDIUM');

    [...page.querySelectorAll('button')]
      .find((button) => button.textContent!.includes('Use suggestion'))!
      .click();
    fixture.detectChanges();

    expect(field('category').value).toBe('3');
    expect(field('priority').value).toBe('HIGH');
    expect(page.textContent).not.toContain('Use suggestion');
    server.verify();
  });
});
