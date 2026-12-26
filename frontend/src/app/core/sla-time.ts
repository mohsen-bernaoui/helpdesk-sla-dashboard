import { TicketSummary } from './models';

export type Timing =
  | { kind: 'running'; clock: 'First response' | 'Resolution'; dueAt: number }
  | { kind: 'paused' }
  | { kind: 'finished'; missed: boolean };

/** The clock an agent has to beat next. Mirrors the server's rules for which clocks run. */
export function timingOf(ticket: TicketSummary): Timing {
  if (ticket.status === 'RESOLVED' || ticket.status === 'CLOSED') {
    return { kind: 'finished', missed: ticket.slaState === 'BREACHED' };
  }
  const clocks: { kind: 'running'; clock: 'First response' | 'Resolution'; dueAt: number }[] = [];
  if (!ticket.firstRespondedAt) {
    clocks.push({
      kind: 'running',
      clock: 'First response',
      dueAt: Date.parse(ticket.firstResponseDueAt),
    });
  }
  if (ticket.status !== 'WAITING_ON_CUSTOMER') {
    clocks.push({
      kind: 'running',
      clock: 'Resolution',
      dueAt: Date.parse(ticket.resolutionDueAt),
    });
  }
  clocks.sort((a, b) => a.dueAt - b.dueAt);
  return clocks[0] ?? { kind: 'paused' };
}

export function duration(millis: number): string {
  const seconds = Math.floor(Math.abs(millis) / 1000);
  const days = Math.floor(seconds / 86_400);
  const hours = Math.floor((seconds % 86_400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) return `${days}d ${hours}h`;
  if (hours > 0) return `${hours}h ${String(minutes).padStart(2, '0')}m`;
  if (minutes >= 10) return `${minutes}m`;
  return `${minutes}m ${String(seconds % 60).padStart(2, '0')}s`;
}

export function remaining(dueAt: number, now: number): string {
  return now > dueAt ? `${duration(now - dueAt)} overdue` : `${duration(dueAt - now)} left`;
}

export function minutesLabel(minutes: number): string {
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor((minutes % 1440) / 60);
  const rest = minutes % 60;
  return [days && `${days} d`, hours && `${hours} h`, rest && `${rest} min`]
    .filter(Boolean)
    .join(' ');
}
