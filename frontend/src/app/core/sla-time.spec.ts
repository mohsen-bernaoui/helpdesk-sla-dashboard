import { duration, minutesLabel, remaining, timingOf } from './sla-time';
import { TicketSummary } from './models';

const ticket = (changes: Partial<TicketSummary>) =>
  ({
    status: 'OPEN',
    slaState: 'ON_TRACK',
    firstRespondedAt: null,
    firstResponseDueAt: '2026-03-02T10:00:00Z',
    resolutionDueAt: '2026-03-02T13:00:00Z',
    ...changes,
  }) as TicketSummary;

describe('timingOf', () => {
  it('shows the first response while nobody has replied', () => {
    expect(timingOf(ticket({}))).toMatchObject({ clock: 'First response' });
  });

  it('moves to resolution after a reply', () => {
    const replied = ticket({ firstRespondedAt: '2026-03-02T09:30:00Z' });
    expect(timingOf(replied)).toMatchObject({ clock: 'Resolution' });
  });

  it('pauses only the resolution clock while waiting on the customer', () => {
    const waiting = ticket({ status: 'WAITING_ON_CUSTOMER' });
    expect(timingOf(waiting)).toMatchObject({ clock: 'First response' });
    expect(timingOf({ ...waiting, firstRespondedAt: '2026-03-02T09:30:00Z' })).toEqual({
      kind: 'paused',
    });
  });

  it('reports whether a finished ticket missed a deadline', () => {
    expect(timingOf(ticket({ status: 'RESOLVED', slaState: 'BREACHED' }))).toEqual({
      kind: 'finished',
      missed: true,
    });
  });
});

describe('time text', () => {
  it('counts seconds only when little time is left', () => {
    expect(duration(4 * 60_000 + 5_000)).toBe('4m 05s');
    expect(duration(45 * 60_000)).toBe('45m');
    expect(duration(3_900_000)).toBe('1h 05m');
    expect(duration(50 * 3_600_000)).toBe('2d 2h');
  });

  it('says when a deadline has passed', () => {
    expect(remaining(1_000_000, 940_000)).toBe('1m 00s left');
    expect(remaining(940_000, 1_000_000)).toBe('1m 00s overdue');
  });

  it('spells out policy targets', () => {
    expect(minutesLabel(1500)).toBe('1 d 1 h');
    expect(minutesLabel(15)).toBe('15 min');
  });
});
